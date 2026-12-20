package xy.hrvapp.xiaomi;

import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.net.SocketTimeoutException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

final class SppV2 implements AutoCloseable {
    static final int COMMAND_CHANNEL = 1;
    static final int ACTIVITY_CHANNEL = 5;
    private static final int NACK = 0;
    private static final int ACK = 1;
    private static final int CONFIG = 2;
    private static final int DATA = 3;
    private static final int VERSION = 16;
    private static final byte[] VERSION_REQUEST = {
            (byte) 0xba, (byte) 0xdc, (byte) 0xfe, 0, (byte) 0xc0, 3, 0, 0, 0, 0, (byte) 0xef
    };
    private static final byte[] START_SESSION = {
            1, 1, 3, 0, 1, 0, 0, 2, 2, 0, 0, (byte) 0xfc, 3, 2, 0, 32, 0, 4, 2, 0, 0x10, 0x27
    };
    private static final byte[] EMPTY = new byte[0];
    private static final int READ_QUEUE_CAPACITY = 32;
    private static final int MAX_EARLY_DATA_FRAMES = 8192;
    private static final int MAX_EARLY_DATA_BYTES = 17 * 1024 * 1024;

    record Data(int channel, boolean encrypted, byte[] payload) {}

    private record Frame(int type, int sequence, byte[] payload) {}

    private record Received(Frame frame, IOException error) {}

    private final InputStream input;
    private final OutputStream output;
    private final Thread reader;
    private final Consumer<String> trace;
    private final ArrayBlockingQueue<Received> incoming = new ArrayBlockingQueue<>(READ_QUEUE_CAPACITY);
    private final ArrayDeque<Data> buffered = new ArrayDeque<>();
    private int bufferedBytes;
    private int sendSequence;
    private int expectedSequence = -1;

    SppV2(InputStream input, OutputStream output) {
        this(input, output, null);
    }

    SppV2(InputStream input, OutputStream output, Consumer<String> trace) {
        this.input = input;
        this.output = output;
        this.trace = trace;
        reader = new Thread(this::read, "xiaomi-spp-reader");
        reader.setDaemon(true);
        reader.start();
    }

    void start() throws IOException {
        write(VERSION_REQUEST);
        Frame version = take(deadline(5));
        if (version.type != VERSION || version.payload.length == 0 || version.payload[0] != 2) {
            throw new IOException("Expected Xiaomi SPP protocol version 2");
        }
        write(encode(CONFIG, 0, START_SESSION));
        Frame response = take(deadline(10));
        if (response.type != CONFIG || response.payload.length == 0 || response.payload[0] != 2) {
            throw new IOException("Xiaomi SPP session was not accepted");
        }
    }

    void sendCommand(boolean encrypted, byte[] bytes) throws IOException {
        byte[] body = new byte[2 + bytes.length];
        body[0] = COMMAND_CHANNEL;
        body[1] = (byte) (encrypted ? 2 : 1);
        System.arraycopy(bytes, 0, body, 2, bytes.length);
        int sequence = sendSequence;
        int next = (sequence + 1) & 255;
        byte[] packet = encode(DATA, sequence, body);
        for (int attempt = 0; attempt < 3; attempt++) {
            write(packet);
            long until = deadline(10);
            try {
                while (true) {
                    Frame frame = take(until);
                    if (frame.type == ACK && frame.sequence == sequence
                            || frame.type == NACK && frame.sequence == next) {
                        sendSequence = next;
                        return;
                    }
                    if (frame.type == NACK && frame.sequence == sequence) {
                        break;
                    }
                    Data data = accept(frame);
                    if (data != null) {
                        if (buffered.size() >= MAX_EARLY_DATA_FRAMES
                                || data.payload.length > MAX_EARLY_DATA_BYTES - bufferedBytes) {
                            throw new IOException("Too much Xiaomi SPP data before transport acknowledgement");
                        }
                        buffered.add(data);
                        bufferedBytes += data.payload.length;
                    }
                }
            } catch (SocketTimeoutException ex) {
                if (attempt == 2) {
                    throw ex;
                }
            }
        }
        throw new IOException("Xiaomi SPP command was not acknowledged");
    }

    Data receive(long until) throws IOException {
        if (until - System.nanoTime() <= 0) {
            throw new SocketTimeoutException("Xiaomi SPP response timed out");
        }
        Data data = buffered.poll();
        if (data != null) {
            bufferedBytes -= data.payload.length;
        }
        while (data == null) {
            data = accept(take(until));
        }
        return data;
    }

    static long deadline(int seconds) {
        return System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds);
    }

    private Data accept(Frame frame) throws IOException {
        if (frame.type != DATA) {
            return null;
        }
        if (expectedSequence < 0) {
            expectedSequence = frame.sequence;
        }
        int distance = (frame.sequence - expectedSequence) & 255;
        if (distance != 0) {
            write(distance < 128 ? encode(NACK, expectedSequence, EMPTY) : encode(ACK, frame.sequence, EMPTY));
            return null;
        }
        if (frame.payload.length < 2) {
            throw new IOException("Truncated Xiaomi SPP data frame");
        }
        int operation = Byte.toUnsignedInt(frame.payload[1]);
        write(encode(ACK, frame.sequence, EMPTY));
        expectedSequence = (expectedSequence + 1) & 255;
        if (operation != 1 && operation != 2) {
            return null;
        }
        return new Data(frame.payload[0] & 15, operation == 2,
                Arrays.copyOfRange(frame.payload, 2, frame.payload.length));
    }

    private void read() {
        try {
            incoming.put(new Received(readVersion(), null));
            while (!Thread.currentThread().isInterrupted()) {
                incoming.put(new Received(readFrame(), null));
            }
        } catch (IOException ex) {
            try {
                incoming.put(new Received(null, ex));
            } catch (InterruptedException stopped) {
                Thread.currentThread().interrupt();
            }
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        }
    }

    private Frame take(long deadline) throws IOException {
        try {
            long remaining = deadline - System.nanoTime();
            Received value = remaining > 0 ? incoming.poll(remaining, TimeUnit.NANOSECONDS) : null;
            if (value == null) {
                throw new SocketTimeoutException("Xiaomi SPP response timed out");
            }
            if (value.error != null) {
                throw value.error;
            }
            return value.frame;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new InterruptedIOException("Xiaomi SPP transfer interrupted");
        }
    }

    private Frame readVersion() throws IOException {
        byte[] header = readExactly(input, 7);
        if ((header[0] & 255) != 0xba || (header[1] & 255) != 0xdc
                || (header[2] & 255) != 0xfe || header[3] != 0) {
            throw new IOException("Invalid Xiaomi SPP version response header");
        }
        int length = u16(header, 5);
        if (length < 3 || length > 64) {
            throw new IOException("Invalid Xiaomi SPP version response length");
        }
        byte[] body = readExactly(input, length + 1);
        if ((body[length] & 255) != 0xef) {
            throw new IOException("Invalid Xiaomi SPP version response trailer");
        }
        if (trace != null) {
            trace.accept("SPP RX version=" + (length > 3 ? Byte.toUnsignedInt(body[3]) : "missing"));
        }
        return new Frame(VERSION, 0, Arrays.copyOfRange(body, 3, length));
    }

    private Frame readFrame() throws IOException {
        byte[] header = readExactly(input, 8);
        if ((header[0] & 255) != 0xa5 || (header[1] & 255) != 0xa5) {
            throw new IOException("Invalid Xiaomi SPP V2 frame header");
        }
        byte[] payload = readExactly(input, u16(header, 4));
        if (crc16(payload) != u16(header, 6)) {
            throw new IOException("Xiaomi SPP frame CRC16 mismatch");
        }
        int type = header[2] & 15;
        int sequence = Byte.toUnsignedInt(header[3]);
        if (trace != null) {
            traceFrame("RX", type, sequence, payload.length, payload, 0);
        }
        return new Frame(type, sequence, payload);
    }

    private void write(byte[] packet) throws IOException {
        output.write(packet);
        output.flush();
        if (trace != null) {
            if (packet == VERSION_REQUEST) {
                trace.accept("SPP TX version request flags=" + Byte.toUnsignedInt(packet[4]));
            } else {
                traceFrame("TX", packet[2] & 15, Byte.toUnsignedInt(packet[3]), packet.length - 8, packet, 8);
            }
        }
    }

    private void traceFrame(String direction, int type, int sequence, int length, byte[] bytes, int start) {
        String channel = type == DATA && length >= 2
                ? " channel=" + (bytes[start] & 15) + " encrypted=" + (bytes[start + 1] == 2) : "";
        trace.accept("SPP " + direction + " type=" + type + " seq=" + sequence + " bytes=" + length + channel);
    }

    static byte[] encode(int type, int sequence, byte[] payload) {
        return ByteBuffer.allocate(8 + payload.length).order(ByteOrder.LITTLE_ENDIAN)
                .putShort((short) 0xa5a5).put((byte) type).put((byte) sequence)
                .putShort((short) payload.length).putShort((short) crc16(payload)).put(payload).array();
    }

    private static byte[] readExactly(InputStream input, int length) throws IOException {
        byte[] bytes = new byte[length];
        int offset = 0;
        while (offset < length) {
            int count = input.read(bytes, offset, length - offset);
            if (count < 0) {
                throw new EOFException("Xiaomi SPP connection closed");
            }
            offset += count;
        }
        return bytes;
    }

    private static int u16(byte[] bytes, int offset) {
        return (bytes[offset] & 255) | ((bytes[offset + 1] & 255) << 8);
    }

    private static int crc16(byte[] bytes) {
        int crc = 0;
        for (byte value : bytes) {
            crc ^= value & 255;
            for (int bit = 0; bit < 8; bit++) {
                crc = (crc >>> 1) ^ ((crc & 1) == 0 ? 0 : 0xa001);
            }
        }
        return crc;
    }

    @Override
    public void close() {
        reader.interrupt();
    }
}
