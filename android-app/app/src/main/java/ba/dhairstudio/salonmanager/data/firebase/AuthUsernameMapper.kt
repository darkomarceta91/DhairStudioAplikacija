package ba.dhairstudio.salonmanager.data.firebase

import android.util.Patterns
import ba.dhairstudio.salonmanager.BuildConfig

sealed interface UsernameResolution {
    data class Success(val email: String) : UsernameResolution
    data object InvalidUsername : UsernameResolution
}

object AuthUsernameMapper {
    private const val ALLOWED_USERNAME = "dragana.marceta"
    private const val DEFAULT_DRAGANA_EMAIL = "draganamarceta1996@gmail.com"
    const val EXPECTED_DRAGANA_UID = "CalPb2mYXGVUqyA7hBxUUGvnTQd2"

    fun resolveEmail(username: String): UsernameResolution {
        val normalized = username.trim().lowercase()
        if (normalized != ALLOWED_USERNAME) {
            return UsernameResolution.InvalidUsername
        }

        val configuredEmail = BuildConfig.DRAGANA_AUTH_EMAIL.trim()
        val resolvedEmail = if (
            configuredEmail.isNotEmpty() &&
            Patterns.EMAIL_ADDRESS.matcher(configuredEmail).matches()
        ) {
            configuredEmail
        } else {
            DEFAULT_DRAGANA_EMAIL
        }

        return UsernameResolution.Success(resolvedEmail)
    }
}
