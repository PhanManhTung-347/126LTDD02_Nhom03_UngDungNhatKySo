package com.example.nhom03_nhatkyso.feature.onboarding

import android.os.Bundle
import android.view.View
import androidx.navigation.fragment.findNavController
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.core.ui.*
import com.example.nhom03_nhatkyso.databinding.FragmentOnboardingIntroBinding

class IntroFragment : BaseBindingFragment<FragmentOnboardingIntroBinding>(
    R.layout.fragment_onboarding_intro, FragmentOnboardingIntroBinding::bind
) {
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        configureToolbar(binding.toolbar, getString(R.string.app_name), back = false, large = true)
        binding.itemDiary.tvTitle.setText(R.string.intro_diary)
        binding.itemDiary.tvSubtitle.setText(R.string.intro_diary_body)
        binding.itemJourney.tvTitle.setText(R.string.intro_journey)
        binding.itemJourney.tvSubtitle.setText(R.string.intro_journey_body)
        binding.itemDiary.root.setOnClickListener { showMessage(getString(R.string.intro_diary), getString(R.string.intro_diary_body)) }
        binding.itemJourney.root.setOnClickListener { showMessage(getString(R.string.intro_journey), getString(R.string.intro_journey_body)) }
        binding.btnStart.setOnClickListener { findNavController().navigate(R.id.permissionFragment) }
    }
}
