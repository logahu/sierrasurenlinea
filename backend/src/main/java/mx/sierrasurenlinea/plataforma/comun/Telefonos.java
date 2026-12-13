package mx.sierrasurenlinea.plataforma.comun;

import jakarta.ws.rs.core.Response.Status;

/** Números de WhatsApp de los negocios. */
public final class Telefonos {

    private Telefonos() {
    }

    /** Normaliza el número para wa.me: solo dígitos y con lada de país (52 si vienen 10 dígitos). */
    public static String whatsapp(String capturado) {
        String digitos = capturado == null ? "" : capturado.replaceAll("\\D", "");
        if (digitos.length() == 10) {
            digitos = "52" + digitos; // número mexicano capturado sin lada de país
        }
        if (digitos.length() < 11 || digitos.length() > 15) {
            throw Errores.de(Status.BAD_REQUEST,
                    "El WhatsApp debe tener 10 dígitos (o la lada de país y el número).");
        }
        return digitos;
    }
}
