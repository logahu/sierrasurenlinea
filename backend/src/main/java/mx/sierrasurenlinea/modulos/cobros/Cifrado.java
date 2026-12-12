package mx.sierrasurenlinea.modulos.cobros;

import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Optional;

/**
 * Cifra los tokens de Mercado Pago de cada negocio (AES-256-GCM) y firma los datos que viajan por
 * el navegador (HMAC-SHA256). La llave es {@code COBROS_LLAVE}: 32 bytes en Base64.
 */
@ApplicationScoped
public class Cifrado {

    private static final SecureRandom AZAR = new SecureRandom();

    @ConfigProperty(name = "sierrasur.cobros.llave")
    Optional<String> llaveBase64;

    public boolean listo() {
        return llave() != null;
    }

    private byte[] llave() {
        String b = llaveBase64.orElse("").trim();
        if (b.isEmpty()) {
            return null;
        }
        try {
            byte[] k = Base64.getDecoder().decode(b);
            return k.length == 32 ? k : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private byte[] exigirLlave() {
        byte[] k = llave();
        if (k == null) {
            throw new IllegalStateException("Falta COBROS_LLAVE (32 bytes en Base64).");
        }
        return k;
    }

    public String cifrar(String texto) {
        if (texto == null) {
            return null;
        }
        try {
            byte[] iv = new byte[12];
            AZAR.nextBytes(iv);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(exigirLlave(), "AES"), new GCMParameterSpec(128, iv));
            byte[] cifrado = c.doFinal(texto.getBytes(StandardCharsets.UTF_8));
            byte[] todo = new byte[iv.length + cifrado.length];
            System.arraycopy(iv, 0, todo, 0, iv.length);
            System.arraycopy(cifrado, 0, todo, iv.length, cifrado.length);
            return Base64.getEncoder().encodeToString(todo);
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("No se pudo cifrar", e);
        }
    }

    public String descifrar(String guardado) {
        if (guardado == null) {
            return null;
        }
        try {
            byte[] todo = Base64.getDecoder().decode(guardado);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, new SecretKeySpec(exigirLlave(), "AES"), new GCMParameterSpec(128, todo, 0, 12));
            return new String(c.doFinal(todo, 12, todo.length - 12), StandardCharsets.UTF_8);
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("No se pudo descifrar el token guardado", e);
        }
    }

    /** {@code datos.firma}, con la firma en Base64 URL. */
    public String firmar(String datos) {
        return datos + "." + hmac(datos);
    }

    /** Los datos si la firma es buena; si no, vacío. */
    public Optional<String> verificar(String firmado) {
        if (firmado == null) {
            return Optional.empty();
        }
        int punto = firmado.lastIndexOf('.');
        if (punto <= 0) {
            return Optional.empty();
        }
        String datos = firmado.substring(0, punto);
        byte[] esperada = hmac(datos).getBytes(StandardCharsets.US_ASCII);
        byte[] recibida = firmado.substring(punto + 1).getBytes(StandardCharsets.US_ASCII);
        return MessageDigest.isEqual(esperada, recibida) ? Optional.of(datos) : Optional.empty();
    }

    private String hmac(String datos) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(exigirLlave(), "HmacSHA256"));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(datos.getBytes(StandardCharsets.UTF_8)));
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("No se pudo firmar", e);
        }
    }

    /** Un identificador aleatorio para enlaces públicos (no se puede adivinar). */
    public static String tokenAleatorio() {
        byte[] b = new byte[18];
        AZAR.nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }
}
