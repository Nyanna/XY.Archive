package xy.hrvapp.xiaomi;

import com.google.protobuf.CodedInputStream;
import com.google.protobuf.CodedOutputStream;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

final class XiaomiMessages {
    static final int AUTH = 1;
    static final int HEALTH = 8;
    static final int NONCE = 26;
    static final int CONFIRM = 27;
    static final int TODAY = 1;
    static final int PAST = 2;
    static final int REQUEST_FILE = 3;

    record Command(int type, int subtype, int status, byte[] account, byte[] health) {
        static Command parse(byte[] bytes) throws IOException {
            var in = CodedInputStream.newInstance(bytes);
            int type = -1;
            int subtype = -1;
            int status = 0;
            byte[] account = null;
            byte[] health = null;
            for (int tag; (tag = in.readTag()) != 0; ) {
                switch (tag) {
                    case 8 -> type = in.readUInt32();
                    case 16 -> subtype = in.readUInt32();
                    case 26 -> account = in.readByteArray();
                    case 82 -> health = in.readByteArray();
                    case 800 -> status = in.readUInt32();
                    default -> skip(in, tag);
                }
            }
            return new Command(type, subtype, status, account, health);
        }

        void requireSuccess() throws IOException {
            if (status != 0) {
                throw new IOException("Xiaomi command failed: " + type + "/" + subtype + " status " + status);
            }
        }
    }

    static byte[] nonce(byte[] phoneNonce) throws IOException {
        return auth(NONCE, 30, output(out -> out.writeByteArray(1, phoneNonce)));
    }

    static byte[] confirm(byte[] proof, byte[] companion) throws IOException {
        return auth(CONFIRM, 32, output(out -> {
            out.writeByteArray(1, proof);
            out.writeByteArray(2, companion);
        }));
    }

    private static byte[] auth(int subtype, int field, byte[] bytes) throws IOException {
        return command(AUTH, subtype, 3, output(out -> out.writeByteArray(field, bytes)));
    }

    static byte[] companion(int sdk, String model, String language) throws IOException {
        return output(out -> {
            out.writeUInt32(1, 0);
            out.writeFloat(2, sdk);
            out.writeString(3, model);
            out.writeUInt32(4, 224);
            out.writeString(5, language);
        });
    }

    static byte[] listToday() throws IOException {
        byte[] request = output(out -> out.writeUInt32(1, 0));
        byte[] health = output(out -> out.writeByteArray(5, request));
        return command(HEALTH, TODAY, 10, health);
    }

    static byte[] listPast() throws IOException {
        return command(HEALTH, PAST, 0, null);
    }

    static byte[] requestFile(byte[] id) throws IOException {
        return command(HEALTH, REQUEST_FILE, 10, output(out -> out.writeByteArray(2, id)));
    }

    static byte[] field(byte[] message, int fieldNumber) throws IOException {
        if (message == null) {
            return null;
        }
        var in = CodedInputStream.newInstance(message);
        byte[] result = null;
        int expectedTag = (fieldNumber << 3) | 2;
        for (int tag; (tag = in.readTag()) != 0; ) {
            if (tag == expectedTag) {
                result = in.readByteArray();
            } else {
                skip(in, tag);
            }
        }
        return result;
    }

    private static void skip(CodedInputStream in, int tag) throws IOException {
        if (!in.skipField(tag)) {
            throw new IOException("Unexpected end group in Xiaomi message");
        }
    }

    private static byte[] command(int type, int subtype, int field, byte[] body) throws IOException {
        return output(out -> {
            out.writeUInt32(1, type);
            out.writeUInt32(2, subtype);
            if (body != null) {
                out.writeByteArray(field, body);
            }
        });
    }

    private interface Encoding {
        void write(CodedOutputStream out) throws IOException;
    }

    private static byte[] output(Encoding encoding) throws IOException {
        var bytes = new ByteArrayOutputStream();
        var out = CodedOutputStream.newInstance(bytes);
        encoding.write(out);
        out.flush();
        return bytes.toByteArray();
    }

    private XiaomiMessages() {}
}
