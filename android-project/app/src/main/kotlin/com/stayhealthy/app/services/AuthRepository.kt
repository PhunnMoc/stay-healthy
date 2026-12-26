package com.stayhealthy.app.services

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.stayhealthy.app.domain.ProfileValidator
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

data class AuthUser(
    val uid: String,
    val email: String?,
)

class AuthRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
) {
    fun currentUser(): AuthUser? = auth.currentUser?.toAuthUser()

    fun observeAuthState(): Flow<AuthUser?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            trySend(firebaseAuth.currentUser?.toAuthUser())
        }
        auth.addAuthStateListener(listener)
        trySend(auth.currentUser?.toAuthUser())
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    suspend fun signIn(email: String, password: String): Result<AuthUser> {
        val validation = ProfileValidator.validateAuthInput(email, password)
        if (!validation.isValid) {
            return Result.failure(IllegalArgumentException(validation.errorMessage))
        }
        return runCatching {
            val result = auth.signInWithEmailAndPassword(email.trim(), password).await()
            val user = result.user ?: error("Không lấy được thông tin người dùng sau khi đăng nhập.")
            user.toAuthUser()
        }.recoverCatching { throwable ->
            throw IllegalStateException(mapThrowable(throwable), throwable)
        }
    }

    suspend fun signUp(email: String, password: String): Result<AuthUser> {
        val validation = ProfileValidator.validateAuthInput(email, password)
        if (!validation.isValid) {
            return Result.failure(IllegalArgumentException(validation.errorMessage))
        }
        return runCatching {
            val result = auth.createUserWithEmailAndPassword(email.trim(), password).await()
            val user = result.user ?: error("Không lấy được thông tin người dùng sau khi đăng ký.")
            user.toAuthUser()
        }.recoverCatching { throwable ->
            throw IllegalStateException(mapThrowable(throwable), throwable)
        }
    }

    fun signOut() {
        auth.signOut()
    }

    private fun mapThrowable(throwable: Throwable): String {
        if (throwable is FirebaseNetworkException) {
            return "Không có kết nối mạng. Vui lòng kiểm tra internet và thử lại."
        }
        val errorCode = (throwable as? FirebaseAuthException)?.errorCode
        return ProfileValidator.mapAuthErrorCodeToVietnamese(errorCode, throwable.message)
    }

    private fun FirebaseUser.toAuthUser(): AuthUser = AuthUser(uid = uid, email = email)
}
