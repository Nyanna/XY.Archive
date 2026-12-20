package xy.hrvapp.xiaomi;

import org.bouncycastle.crypto.InvalidCipherTextException;
import org.bouncycastle.crypto.engines.AESEngine;
import org.bouncycastle.crypto.modes.CCMBlockCipher;
import org.bouncycastle.crypto.params.AEADParameters;
import org.bouncycastle.crypto.params.KeyParameter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

final class XiaomiSessionCrypto implements AutoCloseable {
  private static final String HMAC = "HmacSHA256";
  private static final byte[] INFO = "miwear-auth".getBytes(StandardCharsets.US_ASCII);
  private final byte[] inboundKey;
  private final byte[] outboundKey;
  private final byte[] companionNonce;

  private XiaomiSessionCrypto(byte[] keys, byte[] nonces) {
    inboundKey = Arrays.copyOfRange(keys, 0, 16);
    outboundKey = Arrays.copyOfRange(keys, 16, 32);
    companionNonce = new byte[12];
    System.arraycopy(nonces, 4, companionNonce, 0, 4);
  }

  static XiaomiSessionCrypto verify(byte[] secret, byte[] phone, byte[] watch, byte[] proof) throws IOException {
    if (watch == null || watch.length != 16 || proof == null || proof.length != 32)
      throw new IOException("Invalid Xiaomi authentication challenge");
    byte[] prk = null;
    byte[] keys = null;
    byte[] nonces = null;
    try {
      prk = hmac(join(phone, watch), secret);
      keys = hmac(prk, INFO, new byte[] { 1 });
      nonces = hmac(prk, keys, INFO, new byte[] { 2 });
      var session = new XiaomiSessionCrypto(keys, nonces);
      if (!MessageDigest.isEqual(proof, hmac(session.inboundKey, watch, phone))) {
        session.close();
        throw new IOException("Xiaomi authentication failed; check the device key");
      }
      return session;
    } catch (GeneralSecurityException ex) {
      throw new IOException("Could not initialize Xiaomi session authentication", ex);
    } finally {
      clear(prk);
      clear(keys);
      clear(nonces);
    }
  }

  byte[] confirm(byte[] phone, byte[] watch, byte[] companion) throws IOException {
    try {
      var ccm = CCMBlockCipher.newInstance(AESEngine.newInstance());
      ccm.init(true, new AEADParameters(new KeyParameter(outboundKey), 32, companionNonce));
      byte[] encrypted = new byte[ccm.getOutputSize(companion.length)];
      int written = ccm.processBytes(companion, 0, companion.length, encrypted, 0);
      written += ccm.doFinal(encrypted, written);
      return XiaomiMessages.confirm(hmac(outboundKey, phone, watch), Arrays.copyOf(encrypted, written));
    } catch (GeneralSecurityException | InvalidCipherTextException ex) {
      throw new IOException("Could not prepare Xiaomi authentication confirmation", ex);
    }
  }

  byte[] encrypt(byte[] payload) throws IOException {
    return crypt(Cipher.ENCRYPT_MODE, outboundKey, payload);
  }

  byte[] decrypt(byte[] payload) throws IOException {
    return crypt(Cipher.DECRYPT_MODE, inboundKey, payload);
  }

  private static byte[] crypt(int mode, byte[] key, byte[] input) throws IOException {
    try {
      var cipher = Cipher.getInstance("AES/CTR/NoPadding");
      cipher.init(mode, new SecretKeySpec(key, "AES"), new IvParameterSpec(key));
      return cipher.doFinal(input);
    } catch (GeneralSecurityException ex) {
      throw new IOException("Could not process Xiaomi session payload", ex);
    }
  }

  private static byte[] hmac(byte[] key, byte[]... data) throws GeneralSecurityException {
    var mac = Mac.getInstance(HMAC);
    mac.init(new SecretKeySpec(key, HMAC));
    for (byte[] part : data) {
      mac.update(part);
    }
    return mac.doFinal();
  }

  private static byte[] join(byte[] first, byte[] second) {
    byte[] result = Arrays.copyOf(first, first.length + second.length);
    System.arraycopy(second, 0, result, first.length, second.length);
    return result;
  }

  private static void clear(byte[] bytes) {
    if (bytes != null)
      Arrays.fill(bytes, (byte) 0);
  }

  @Override
  public void close() {
    clear(inboundKey);
    clear(outboundKey);
    clear(companionNonce);
  }
}
