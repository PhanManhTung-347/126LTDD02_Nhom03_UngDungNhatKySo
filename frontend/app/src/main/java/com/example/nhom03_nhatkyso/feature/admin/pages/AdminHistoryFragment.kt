package com.example.nhom03_nhatkyso.feature.admin.pages

import com.example.nhom03_nhatkyso.R

class AdminHistoryFragment :
    AdminBackupListPage(
        layoutId = R.layout.fragment_admin_history,
        accountHistory = true
    )