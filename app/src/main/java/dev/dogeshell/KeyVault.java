package dev.dogeshell;

import android.content.*;
import android.security.keystore.*;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.*;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;

final class KeyVault {
  private static final String ALIAS = "dogeshell.ai.v1";

  static SecretKey key() throws Exception {
    KeyStore store = KeyStore.getInstance("AndroidKeyStore");
    store.load(null);
    if (store.containsAlias(ALIAS)) return (SecretKey) store.getKey(ALIAS, null);
    KeyGenerator gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
    gen.init(
        new KeyGenParameterSpec.Builder(
                ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .build());
    return gen.generateKey();
  }

  static void save(SharedPreferences prefs, String endpoint, String token, String model)
      throws Exception {
    Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
    c.init(Cipher.ENCRYPT_MODE, key());
    c.updateAAD(endpoint.getBytes(StandardCharsets.UTF_8));
    String sealed =
        Base64.encodeToString(c.getIV(), Base64.NO_WRAP)
            + "."
            + Base64.encodeToString(
                c.doFinal(token.getBytes(StandardCharsets.UTF_8)), Base64.NO_WRAP);
    prefs
        .edit()
        .putString("endpoint", endpoint)
        .putString("key", sealed)
        .putString("model", model)
        .apply();
  }

  static String load(SharedPreferences prefs, String endpoint) throws Exception {
    String[] v = prefs.getString("key", "").split("\\.");
    if (v.length != 2) throw new IllegalStateException("Configure your AI provider first");
    Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
    c.init(
        Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, Base64.decode(v[0], Base64.NO_WRAP)));
    c.updateAAD(endpoint.getBytes(StandardCharsets.UTF_8));
    return new String(c.doFinal(Base64.decode(v[1], Base64.NO_WRAP)), StandardCharsets.UTF_8);
  }
}
