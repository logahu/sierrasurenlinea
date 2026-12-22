package mx.com.sierrasurenlinea.chofer.datos

/**
 * El chofer entra con su número de celular, el mismo que la base captura en el panel
 * ("Teléfono (para entrar)"). Mismas reglas que Cliente.normalizarTelefono del backend.
 */
object Telefono {

    /** "+52 951 123 4567" → "9511234567"; null si no quedan 10 dígitos. */
    fun normalizar(texto: String): String? {
        var d = texto.filter(Char::isDigit)
        if (d.length == 12 && d.startsWith("52")) {
            d = d.substring(2)
        } else if (d.length == 13 && d.startsWith("521")) {
            d = d.substring(3)
        }
        return d.takeIf { it.length == 10 }
    }

    /** Solo deja escribir dígitos, espacios, guiones, paréntesis y el "+" inicial. */
    fun limpiarEntrada(texto: String): String =
        texto.filterIndexed { i, c -> c.isDigit() || c == ' ' || c == '-' || c == '(' || c == ')' || (c == '+' && i == 0) }
            .take(18)
}
