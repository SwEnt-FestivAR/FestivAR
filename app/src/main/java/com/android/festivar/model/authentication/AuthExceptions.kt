// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Gemini
package com.android.festivar.model.authentication

open class AuthException(message: String? = null, cause: Throwable? = null) :
    Exception(message, cause)

class InvalidCredentialsException(message: String? = null, cause: Throwable? = null) :
    AuthException(message, cause)

class WeakPasswordException(message: String? = null, cause: Throwable? = null) :
    AuthException(message, cause)

class EmailAlreadyUsedException(message: String? = null, cause: Throwable? = null) :
    AuthException(message, cause)

class NoNetworkException(message: String? = null, cause: Throwable? = null) :
    AuthException(message, cause)
