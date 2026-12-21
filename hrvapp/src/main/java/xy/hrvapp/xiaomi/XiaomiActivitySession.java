package xy.hrvapp.xiaomi;

import java.io.IOException;
import java.security.SecureRandom;
import java.util.function.Consumer;

final class XiaomiActivitySession implements ActivityArchive.Source, AutoCloseable {
  private final SppV2 link;
  private XiaomiSessionCrypto crypto;

  XiaomiActivitySession(SppV2 link) {
    this.link = link;
  }

  void authenticate(byte[] key, int sdk, String model, String language) throws IOException {
    byte[] phone = new byte[16];
    new SecureRandom().nextBytes(phone);
    link.sendCommand(false, XiaomiMessages.nonce(phone));
    var challenge = waitForCommand(XiaomiMessages.AUTH, XiaomiMessages.NONCE);
    byte[] verifier = XiaomiMessages.field(challenge.account(), 31);
    byte[] watch = XiaomiMessages.field(verifier, 1);
    byte[] proof = XiaomiMessages.field(verifier, 2);
    crypto = XiaomiSessionCrypto.verify(key, phone, watch, proof);
    byte[] companion = XiaomiMessages.companion(sdk, model, language);
    link.sendCommand(false, crypto.confirm(phone, watch, companion));
    waitForCommand(XiaomiMessages.AUTH, XiaomiMessages.CONFIRM);
  }

  @Override
  public byte[] listToday() throws IOException {
    sendHealth(XiaomiMessages.listToday());
    return list(XiaomiMessages.TODAY);
  }

  @Override
  public byte[] listPast() throws IOException {
    sendHealth(XiaomiMessages.listPast());
    return list(XiaomiMessages.PAST);
  }

  private byte[] list(int subtype) throws IOException {
    var reply = waitForCommand(XiaomiMessages.HEALTH, subtype);
    byte[] fileIds = XiaomiMessages.field(reply.health(), 2);
    return fileIds == null ? new byte[0] : fileIds;
  }

  @Override
  public byte[] fetch(ActivityFile.Id id) throws IOException {
    return fetch(id, null);
  }

  byte[] fetch(ActivityFile.Id id, Consumer<String> probe) throws IOException {
    if (probe != null)
      probe.accept("Transfer probe request=1 " + ActivityArchive.describe(id));
    var send = sendHealth(XiaomiMessages.requestFile(id.bytes()), probe != null);
    if (probe != null)
      probe.accept("Transfer probe request=1 before-send queued=" + send.queuedFrames() + " buffered=" + send.bufferedFrames());
    var file = new ActivityFile();
    boolean observedFirst = false;
    boolean observedHeader = false;
    long deadline = SppV2.deadline(120);
    long idle = SppV2.deadline(15);
    while (true) {
      var data = link.receive(Math.min(deadline, idle));
      if (data.channel() == SppV2.ACTIVITY_CHANNEL) {
        if (!data.encrypted())
          throw new IOException("Unencrypted Xiaomi activity payload");
        if (probe != null && !observedFirst) {
          boolean beforeSend = data.receivedNanos() - send.sentNanos() < 0;
          probe.accept("Transfer probe request=1 first-frame read-before-send=" + beforeSend);
          observedFirst = true;
        }
        byte[] result = file.add(decode(data));
        if (probe != null && !observedHeader && file.hasHeader()) {
          var received = file.header();
          probe.accept(received == null ? "Transfer probe request=1 first-header invalid" : "Transfer probe request=1 first-header " + ActivityArchive.describe(received) + " id-match=" + id.equals(received));
          observedHeader = true;
        }
        if (result != null)
          return result;
        idle = SppV2.deadline(15);
      } else if (data.channel() == SppV2.COMMAND_CHANNEL && data.encrypted()) {
        var command = XiaomiMessages.Command.parse(decode(data));
        if (command.type() == XiaomiMessages.HEALTH && command.subtype() == XiaomiMessages.REQUEST_FILE)
          command.requireSuccess();
      }
    }
  }

  @Override
  public void acknowledge(ActivityFile.Id id) throws IOException {
    sendHealth(XiaomiMessages.acknowledgeFile(id.bytes()));
  }

  private void sendHealth(byte[] bytes) throws IOException {
    sendHealth(bytes, false);
  }

  private SppV2.ActivitySend sendHealth(byte[] bytes, boolean observeActivity) throws IOException {
    return link.sendCommand(true, crypto.encrypt(bytes), observeActivity);
  }

  private XiaomiMessages.Command waitForCommand(int type, int subtype) throws IOException {
    long deadline = SppV2.deadline(15);
    while (true) {
      var data = link.receive(deadline);
      if (data.channel() != SppV2.COMMAND_CHANNEL)
        continue;
      var command = XiaomiMessages.Command.parse(decode(data));
      if (command.type() == type) {
        if (type == XiaomiMessages.HEALTH && !data.encrypted())
          throw new IOException("Unencrypted Xiaomi health response");
        command.requireSuccess();
        if (command.subtype() == subtype)
          return command;
      }
    }
  }

  private byte[] decode(SppV2.Data data) throws IOException {
    if (!data.encrypted())
      return data.payload();
    if (crypto == null)
      throw new IOException("Encrypted Xiaomi data before authentication");
    return crypto.decrypt(data.payload());
  }

  @Override
  public void close() {
    if (crypto != null)
      crypto.close();
  }
}
