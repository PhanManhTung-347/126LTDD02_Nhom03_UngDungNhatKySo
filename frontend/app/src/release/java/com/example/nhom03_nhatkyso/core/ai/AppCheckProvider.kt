package com.example.nhom03_nhatkyso.core.ai

import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory

internal fun appCheckProvider() = PlayIntegrityAppCheckProviderFactory.getInstance()
