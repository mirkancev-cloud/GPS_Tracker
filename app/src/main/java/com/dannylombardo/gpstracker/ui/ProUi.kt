package com.dannylombardo.gpstracker.ui

import com.dannylombardo.gpstracker.txt
import com.dannylombardo.gpstracker.R
import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.dannylombardo.gpstracker.pro.Entitlement
import com.dannylombardo.gpstracker.pro.Entitlements
import com.dannylombardo.gpstracker.pro.Pro
import com.dannylombardo.gpstracker.pro.ProConfig
import com.dannylombardo.gpstracker.pro.ProFeature
import com.dannylombardo.gpstracker.pro.ProPlan
import com.dannylombardo.gpstracker.pro.Tier

/**
 * The Pro page, used two ways: as "What's in Pro" from Settings ([wanted] null), and as the
 * paywall when someone on the free plan reaches a limit ([wanted] says which).
 *
 * Kept honest on purpose: what stays free comes first, every price is shown in full with
 * what happens after the trial, closing is one tap (the X, Back, or txt(R.string.app_pro_stay_free)) and
 * nothing is pre-selected. None of this is reachable while [ProConfig.ENABLED] is off.
 */
@Composable
internal fun ProScreen(wanted: ProFeature?, onClose: () -> Unit) {
    val context = LocalContext.current
    val entitlement: Entitlement = Pro.entitlement(context)
    val billing = Pro.billing
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 72.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Text(if (wanted != null) txt(R.string.app_pro_part_of) else txt(R.string.app_set_pro), style = MaterialTheme.typography.headlineMedium)
                if (wanted != null) {
                    Text(
                        txt(R.string.app_pro_wanted, wanted.label, wanted.detail.replaceFirstChar { it.lowercase() }),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                GroupedSection(header = txt(R.string.app_pro_free_header)) {
                    GroupedRow(txt(R.string.app_pro_free_drives), subtitle = txt(R.string.app_pro_free_drives_sub))
                    RowDivider(16.dp)
                    GroupedRow(txt(R.string.app_pro_free_fuel), subtitle = txt(R.string.app_pro_free_fuel_sub))
                    RowDivider(16.dp)
                    GroupedRow(txt(R.string.app_pro_free_cars, ProConfig.FREE_CARS))
                    RowDivider(16.dp)
                    GroupedRow(txt(R.string.app_pro_free_backups), subtitle = txt(R.string.app_pro_free_backups_sub))
                    RowDivider(16.dp)
                    GroupedRow(txt(R.string.app_pro_free_logbook), subtitle = txt(R.string.app_pro_free_logbook_sub, ProConfig.FREE_LOGBOOK_DAYS))
                }

                GroupedSection(header = txt(R.string.app_pro_adds)) {
                    ProFeature.entries.forEachIndexed { i, f ->
                        if (i > 0) RowDivider(16.dp)
                        GroupedRow(f.label, subtitle = f.detail)
                    }
                }

                when (entitlement.tier) {
                    Tier.FOUNDING -> GroupedSection(header = txt(R.string.app_pro_founding)) {
                        GroupedRow(txt(R.string.app_pro_founding_row), subtitle = txt(R.string.app_pro_founding_sub))
                    }
                    Tier.PRO -> GroupedSection(header = txt(R.string.app_pro_have)) {
                        GroupedRow(txt(R.string.app_pro_thanks), subtitle = txt(R.string.app_pro_price_lock))
                    }
                    Tier.FREE -> {
                        GroupedSection(
                            header = txt(R.string.app_pro_plans),
                            footer = txt(R.string.app_pro_plans_note, ProConfig.TRIAL_DAYS),
                        ) {
                            ProPlan.entries.forEachIndexed { i, plan ->
                                if (i > 0) RowDivider(16.dp)
                                GroupedRow(
                                    plan.label,
                                    subtitle = Entitlements.priceLine(plan),
                                    trailing = {
                                        TintedButton(
                                            if (billing.canPurchase) txt(R.string.app_pro_choose) else txt(R.string.app_pro_not_yet),
                                            enabled = billing.canPurchase,
                                            onClick = { (context as? Activity)?.let { billing.start(it, plan) } },
                                        )
                                    },
                                )
                            }
                        }
                        PrimaryButton(txt(R.string.app_pro_stay_free), onClick = onClose, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            GlassIconButton(
                Icons.Rounded.Close,
                contentDescription = txt(R.string.app_close),
                onClick = onClose,
                modifier = Modifier.align(Alignment.TopStart).padding(16.dp),
            )
        }
    }
}
