package me.everyone.silentium.client.util.io;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

@dev.raiska.j2c.NativeAnnotation
public final class StorageCipher {
    private static final String FILE_HEADER = "v1";
    private static final int NONCE_LENGTH = 12;
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";

    private final byte[] keyBytes;
    private final SecureRandom secureRandom = new SecureRandom();

    public StorageCipher(String seed) {
        this.keyBytes = createKey(seed);
    }

    public String encrypt(String value) throws GeneralSecurityException {
        byte[] nonce = new byte[NONCE_LENGTH];
        secureRandom.nextBytes(nonce);

        Cipher cipher = Cipher.getInstance(TRANSFORMATION);
        cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(keyBytes, "AES"), new GCMParameterSpec(128, nonce));
        byte[] encrypted = cipher.doFinal(value.getBytes(StandardCharsets.UTF_8));

        return FILE_HEADER
            + ":" + Base64.getEncoder().encodeToString(nonce)
            + ":" + Base64.getEncoder().encodeToString(encrypted);
    }

    public String decrypt(String value) throws GeneralSecurityException {
        String[] parts = value.split(":");
        if (parts.length != 3 || !FILE_HEADER.equals(parts[0])) {
            throw new GeneralSecurityException("Invalid encrypted storage format");
        }

        byte[] nonce = Base64.getDecoder().decode(parts[1]);
        byte[] encrypted = Base64.getDecoder().decode(parts[2]);

        Cipher cipher = Cipher.getInstance(TRANSFORMATION);
        cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(keyBytes, "AES"), new GCMParameterSpec(128, nonce));
        return new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
    }

    private static byte[] createKey(String seed) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(seed.getBytes(StandardCharsets.UTF_8));
            byte[] key = new byte[16];
            System.arraycopy(hash, 0, key, 0, key.length);
            return key;
        } catch (GeneralSecurityException exception) {
            throw new RuntimeException("Unable to create storage encryption key", exception);
        }
    }
}
