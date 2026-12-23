package it.chobady.satori;

import java.io.ByteArrayOutputStream;
import java.security.SecureRandom;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Chiude e apre il file di backup con una password (AES-256-GCM, chiave ricavata con PBKDF2).
 * File: "SATORI1\n" · sale (16) · iv (12) · dati cifrati. Senza la password non si legge, e se è rovinato se ne accorge.
 */
final class Cassaforte {

    private static final byte[] FIRMA = {'S', 'A', 'T', 'O', 'R', 'I', '1', '\n'};
    private static final int SALE = 16, IV = 12, GIRI = 300_000;

    private Cassaforte() { }

    static final class Errore extends Exception { Errore(String m) { super(m); } }

    static byte[] chiudi(byte[] dati, char[] password) throws Exception {
        SecureRandom r = new SecureRandom();
        byte[] sale = new byte[SALE], iv = new byte[IV];
        r.nextBytes(sale);
        r.nextBytes(iv);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, chiave(password, sale), new GCMParameterSpec(128, iv));
        c.updateAAD(FIRMA);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(FIRMA);
        out.write(sale);
        out.write(iv);
        out.write(c.doFinal(dati));
        return out.toByteArray();
    }

    static byte[] apri(byte[] file, char[] password) throws Exception {
        int testa = FIRMA.length + SALE + IV;
        if (file.length < testa + 16 || !Arrays.equals(Arrays.copyOf(file, FIRMA.length), FIRMA)) {
            throw new Errore("Questo non è un backup di Satori.");
        }
        byte[] sale = Arrays.copyOfRange(file, FIRMA.length, FIRMA.length + SALE);
        byte[] iv = Arrays.copyOfRange(file, FIRMA.length + SALE, testa);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE, chiave(password, sale), new GCMParameterSpec(128, iv));
        c.updateAAD(FIRMA);
        try {
            return c.doFinal(file, testa, file.length - testa);
        } catch (javax.crypto.BadPaddingException e) { // comprende AEADBadTagException
            throw new Errore("Password sbagliata, o file rovinato.");
        }
    }

    private static SecretKeySpec chiave(char[] password, byte[] sale) throws Exception {
        PBEKeySpec s = new PBEKeySpec(password, sale, GIRI, 256);
        try {
            return new SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(s).getEncoded(), "AES");
        } finally {
            s.clearPassword();
        }
    }
}
