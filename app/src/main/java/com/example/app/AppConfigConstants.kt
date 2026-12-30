package com.example.app

object AppConfigConstants {
    const val SUPER_ADMIN_EMAIL = "ujualyash@gmail.com"
    const val DERIV_WS_URL = "wss://api.derivws.com/trading/v1/options/ws/public"
    const val DEFAULT_LANGUAGE = "pt"
    const val DEFAULT_BALANCE = 25.0
    const val DEFAULT_RISK_PERCENT = 1.0
    const val DEFAULT_MAX_DAILY_LOSS_PERCENT = 5.0
    const val DEFAULT_SCAN_INTERVAL_SECONDS = 30
    const val DEFAULT_MIN_CONFIDENCE = 68

    // Maximum open markets auto-subscribed at initial connect to stay well under public WS rate limits.
    const val MAX_AUTO_SUBSCRIBED_MARKETS = 12

    data class TargetInstrumentSpec(
        val symbol: String,
        val displayName: String,
        val category: String,
        val defaultMinStake: Double,
        val defaultMinLot: Double,
        val defaultPipSize: Double,
        val contractValuePerPoint: Double,
        val fallbackNote: String? = null
    )

    // Lookup-only metadata used to enrich symbols actually returned by Deriv active_symbols.
    // Never assume a symbol exists unless the live API returns it.
    val INSTRUMENT_METADATA_SPECS: List<TargetInstrumentSpec> = listOf(
        TargetInstrumentSpec(
            symbol = "R_75",
            displayName = "Volatility 75 Index",
            category = "Synthetic",
            defaultMinStake = 0.35,
            defaultMinLot = 0.001,
            defaultPipSize = 0.0001,
            contractValuePerPoint = 1.0
        ),
        TargetInstrumentSpec(
            symbol = "R_25",
            displayName = "Volatility 25 Index",
            category = "Synthetic",
            defaultMinStake = 0.35,
            defaultMinLot = 0.5,
            defaultPipSize = 0.001,
            contractValuePerPoint = 1.0
        ),
        TargetInstrumentSpec(
            symbol = "stpRNG",
            displayName = "Step Index 100",
            category = "Synthetic",
            defaultMinStake = 0.35,
            defaultMinLot = 0.1,
            defaultPipSize = 0.1,
            contractValuePerPoint = 10.0
        ),
        TargetInstrumentSpec(
            symbol = "stpRNG2",
            displayName = "Step Index 200",
            category = "Synthetic",
            defaultMinStake = 0.35,
            defaultMinLot = 0.1,
            defaultPipSize = 0.1,
            contractValuePerPoint = 10.0
        ),
        TargetInstrumentSpec(
            symbol = "stpRNG3",
            displayName = "Step Index 300",
            category = "Synthetic",
            defaultMinStake = 0.35,
            defaultMinLot = 0.1,
            defaultPipSize = 0.1,
            contractValuePerPoint = 10.0
        ),
        TargetInstrumentSpec(
            symbol = "stpRNG4",
            displayName = "Step Index 400",
            category = "Synthetic",
            defaultMinStake = 0.35,
            defaultMinLot = 0.1,
            defaultPipSize = 0.1,
            contractValuePerPoint = 10.0
        ),
        TargetInstrumentSpec(
            symbol = "stpRNG5",
            displayName = "Step Index 500",
            category = "Synthetic",
            defaultMinStake = 0.35,
            defaultMinLot = 0.1,
            defaultPipSize = 0.1,
            contractValuePerPoint = 10.0
        ),
        TargetInstrumentSpec(
            symbol = "1HZ200V",
            displayName = "Volatility 200 (1s) Index",
            category = "Synthetic",
            defaultMinStake = 0.35,
            defaultMinLot = 0.05,
            defaultPipSize = 0.01,
            contractValuePerPoint = 1.0
        ),
        TargetInstrumentSpec(
            symbol = "1HZ300V",
            displayName = "Volatility 300 (1s) Index",
            category = "Synthetic",
            defaultMinStake = 0.35,
            defaultMinLot = 0.05,
            defaultPipSize = 0.01,
            contractValuePerPoint = 1.0
        ),
        TargetInstrumentSpec(
            symbol = "1HZ400V",
            displayName = "Volatility 400 (1s) Index",
            category = "Synthetic",
            defaultMinStake = 0.35,
            defaultMinLot = 0.05,
            defaultPipSize = 0.01,
            contractValuePerPoint = 1.0
        ),
        TargetInstrumentSpec(
            symbol = "1HZ500V",
            displayName = "Volatility 500 (1s) Index",
            category = "Synthetic",
            defaultMinStake = 0.35,
            defaultMinLot = 0.05,
            defaultPipSize = 0.01,
            contractValuePerPoint = 1.0
        ),
        TargetInstrumentSpec(
            symbol = "frxXAUUSD",
            displayName = "Gold/USD",
            category = "Commodities",
            defaultMinStake = 1.0,
            defaultMinLot = 0.01,
            defaultPipSize = 0.01,
            contractValuePerPoint = 100.0,
            fallbackNote = "External metals provider required if market is closed or unavailable on Deriv."
        )
    )

    val PREFERRED_SYMBOL_ORDER: List<String> = listOf(
        "R_75", "R_25", "stpRNG", "stpRNG2", "stpRNG3", "stpRNG4", "stpRNG5",
        "1HZ200V", "1HZ300V", "1HZ400V", "1HZ500V",
        "frxXAUUSD", "1HZ75V", "1HZ25V", "1HZ100V"
    )

    fun findSpec(symbol: String): TargetInstrumentSpec? =
        INSTRUMENT_METADATA_SPECS.firstOrNull { it.symbol.equals(symbol, ignoreCase = true) }

    val SCAN_INTERVAL_OPTIONS_SECONDS = listOf(15, 30, 60, 120, 300)
}
