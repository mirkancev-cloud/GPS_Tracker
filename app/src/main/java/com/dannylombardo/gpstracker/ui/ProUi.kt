package com.dannylombardo.gpstracker.ui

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
 * what happens after the trial, closing is one tap (the X, Back, or "Stay on Free") and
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
                Text(if (wanted != null) "That's part of Pro" else "Driven Pro", style = MaterialTheme.typography.headlineMedium)
                if (wanted != null) {
                    Text(
                        "${wanted.label}: ${wanted.detail.replaceFirstChar { it.lowercase() }}. Everything you already have stays as it is.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                GroupedSection(header = "Free, and staying free") {
                    GroupedRow("Unlimited drive logging", subtitle = "Every drive, every route, for as long as you like")
                    RowDivider(16.dp)
                    GroupedRow("Fuel and real L/100km", subtitle = "Fill-ups, receipts, pump scanning")
                    RowDivider(16.dp)
                    GroupedRow("${ProConfig.FREE_CARS} cars")
                    RowDivider(16.dp)
                    GroupedRow("Backups", subtitle = "Your data is always yours to take")
                    RowDivider(16.dp)
                    GroupedRow("Business logbook", subtitle = "The last ${ProConfig.FREE_LOGBOOK_DAYS} days")
                }

                GroupedSection(header = "Pro adds") {
                    ProFeature.entries.forEachIndexed { i, f ->
                        if (i > 0) RowDivider(16.dp)
                        GroupedRow(f.label, subtitle = f.detail)
                    }
                }

                when (entitlement.tier) {
                    Tier.FOUNDING -> GroupedSection(header = "You're a founding member") {
                        GroupedRow("Everything in Pro is yours, free, for life", subtitle = "You were here before Pro existed. Thank you.")
                    }
                    Tier.PRO -> GroupedSection(header = "You have Pro") {
                        GroupedRow("Thank you for supporting Driven", subtitle = "Your price never goes up for as long as you stay subscribed.")
                    }
                    Tier.FREE -> {
                        GroupedSection(
                            header = "Plans",
                            footer = "Prices in Canadian dollars. The yearly plan starts with ${ProConfig.TRIAL_DAYS} days free and is charged when they end unless you cancel first. " +
                                "Price lock: the price you subscribe at never rises for you. Cancel any time in Google Play.",
                        ) {
                            ProPlan.entries.forEachIndexed { i, plan ->
                                if (i > 0) RowDivider(16.dp)
                                GroupedRow(
                                    plan.label,
                                    subtitle = Entitlements.priceLine(plan),
                                    trailing = {
                                        TintedButton(
                                            if (billing.canPurchase) "Choose" else "Not available yet",
                                            enabled = billing.canPurchase,
                                            onClick = { (context as? Activity)?.let { billing.start(it, plan) } },
                                        )
                                    },
                                )
                            }
                        }
                        PrimaryButton("Stay on Free", onClick = onClose, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            GlassIconButton(
                Icons.Rounded.Close,
                contentDescription = "Close",
                onClick = onClose,
                modifier = Modifier.align(Alignment.TopStart).padding(16.dp),
            )
        }
    }
}
