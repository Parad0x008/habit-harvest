package app.mission365.daily;

import static app.mission365.daily.Rules.*;

import android.security.keystore.*;
import java.security.*;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.*;
import org.json.*;

class Vault {
  static SecretKey key;

  static synchronized SecretKey local() throws Exception {
    if (key != null) return key;
    KeyStore s = KeyStore.getInstance("AndroidKeyStore");
    s.load(null);
    if (s.containsAlias("journal-v2")) return key = (SecretKey) s.getKey("journal-v2", null);
    KeyGenerator gen = KeyGenerator.getInstance("AES", "AndroidKeyStore");
    gen.init(
        new KeyGenParameterSpec.Builder(
                "journal-v2", KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes("GCM")
            .setEncryptionPaddings("NoPadding")
            .setKeySize(256)
            .build());
    return key = gen.generateKey();
  }

  static String enc(byte[] bytes) {
    return Base64.getEncoder().encodeToString(bytes);
  }

  static Cipher cipher() throws Exception {
    return Cipher.getInstance("AES/GCM/NoPadding");
  }

  static String seal(String value) throws Exception {
    Cipher c = cipher();
    c.init(Cipher.ENCRYPT_MODE, local());
    return "M2." + enc(c.getIV()) + "." + enc(c.doFinal(value.getBytes("UTF-8")));
  }

  static String open(String value) throws Exception {
    String[] parts = value.split("\\.");
    Cipher c = cipher();
    c.init(
        Cipher.DECRYPT_MODE,
        local(),
        new GCMParameterSpec(128, Base64.getDecoder().decode(parts[1])));
    return new String(c.doFinal(Base64.getDecoder().decode(parts[2])), "UTF-8");
  }

  static SecretKey password(String pass, byte[] salt) throws Exception {
    return new SecretKeySpec(
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(new PBEKeySpec(pass.toCharArray(), salt, 600000, 256))
            .getEncoded(),
        "AES");
  }

  static byte[] bytes(JSONObject x, String k) {
    JSONArray a = x.optJSONArray(k);
    if (a == null) return Base64.getDecoder().decode(str(x, k));
    byte[] b = new byte[a.length()];
    for (int i = 0; i < b.length; i++) b[i] = (byte) a.optInt(i);
    return b;
  }

  static String encrypt(String data, String pass) throws Exception {
    byte[] salt = new byte[16], iv = new byte[12];
    new SecureRandom().nextBytes(salt);
    new SecureRandom().nextBytes(iv);
    Cipher c = cipher();
    c.init(1, password(pass, salt), new GCMParameterSpec(128, iv));
    return obj(
            "salt", enc(salt), "iv", enc(iv), "encrypted", enc(c.doFinal(data.getBytes("UTF-8"))))
        .toString();
  }

  static String decrypt(JSONObject x, String pass) throws Exception {
    Cipher c = cipher();
    c.init(2, password(pass, bytes(x, "salt")), new GCMParameterSpec(128, bytes(x, "iv")));
    return new String(c.doFinal(bytes(x, "encrypted")), "UTF-8");
  }
}
