package com.example.nhom03_nhatkyso.domain.model



sealed class LoginDestination {
    data class SignedIn(val session: UserSession) : LoginDestination()
    object AdminOtp : LoginDestination()
}
