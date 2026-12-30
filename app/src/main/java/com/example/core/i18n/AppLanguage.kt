package com.example.core.i18n

enum class AppLanguage(val code: String, val nativeName: String, val flagLabel: String) {
    PT("pt", "Português", "PT"),
    EN("en", "English", "EN");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: PT
    }
}

class AppStrings(val language: AppLanguage) {
    private val pt: Boolean get() = language == AppLanguage.PT

    // Brand & Common
    val appTitle get() = "TRADING SCANNER PRO AI"
    val appTagline get() = if (pt) "Terminal Institucional de Sinais com IA" else "Institutional AI Trading Signals Terminal"
    val signalsOnlyBadge get() = if (pt) "SOMENTE SINAIS • SEM EXECUÇÃO AUTOMÁTICA" else "SIGNALS ONLY • NO AUTO-TRADING"
    val disclaimerShort get() = if (pt)
        "Análise e sinais educacionais apenas. Nunca executamos ordens reais nem garantimos lucros."
    else
        "Analysis and educational signals only. Real orders are never executed and profits are never guaranteed."
    val loading get() = if (pt) "Carregando..." else "Loading..."
    val retry get() = if (pt) "Tentar novamente" else "Retry"
    val save get() = if (pt) "Salvar" else "Save"
    val back get() = if (pt) "Voltar" else "Back"
    val enabled get() = if (pt) "Ativo" else "Enabled"
    val disabled get() = if (pt) "Desativado" else "Disabled"
    val all get() = if (pt) "Todos" else "All"

    // Directions
    val buy get() = if (pt) "COMPRAR (BUY)" else "BUY"
    val sell get() = if (pt) "VENDER (SELL)" else "SELL"
    val wait get() = if (pt) "AGUARDAR (WAIT)" else "WAIT"

    // Navigation Labels
    val navDashboard get() = if (pt) "Início" else "Home"
    val navCharts get() = if (pt) "Gráficos" else "Charts"
    val navScanner get() = if (pt) "Scanner" else "Scanner"
    val navSignals get() = if (pt) "Sinais" else "Signals"
    val navMore get() = if (pt) "Mais" else "More"

    // Splash, Login & Registration
    val splashInitializing get() = if (pt) "Inicializando terminal seguro..." else "Initializing secure terminal..."
    val loginTitle get() = if (pt) "Acesso ao Terminal" else "Terminal Access"
    val loginSubtitle get() = if (pt)
        "Entre com sua conta Google verificada para sincronizar sinais, alertas, backtests, demo e análises AI."
    else
        "Sign in with your verified Google account to sync signals, alerts, backtests, demo trading, and AI analyses."
    val signInWithGoogle get() = if (pt) "Entrar com Google" else "Sign in with Google"
    val goToRegister get() = if (pt) "Criar conta / Configuração inicial" else "Create account / Initial setup"
    val registerTitle get() = if (pt) "Cadastro & Preferências" else "Registration & Setup"
    val registerSubtitle get() = if (pt)
        "Configure seu idioma padrão e saldo conservador antes de iniciar o acesso via Google."
    else
        "Choose your default language and conservative reference balance before continuing with Google."
    val backToLogin get() = if (pt) "Já tenho conta • Entrar" else "Already have an account • Sign in"
    val authSecurityNote get() = if (pt)
        "Autenticação segura via Google Credential Manager. Nenhuma senha é armazenada no app."
    else
        "Secured via Google Credential Manager. No passwords are stored in the app."
    val accountDisabledTitle get() = if (pt) "Conta Desativada" else "Account Disabled"
    val accountDisabledBody get() = if (pt)
        "Sua conta foi suspensa pelo administrador. Entre em contato com o suporte."
    else
        "Your account has been suspended by an administrator. Contact support."

    // Connection & Data Quality
    val statusConnected get() = if (pt) "Deriv AO VIVO" else "CONNECTED"
    val statusScanning get() = if (pt) "ESCANEANDO" else "SCANNING"
    val statusConnecting get() = if (pt) "CONECTANDO" else "CONNECTING"
    val statusReconnecting get() = if (pt) "RECONECTANDO" else "RECONNECTING"
    val statusDisconnected get() = if (pt) "DESCONECTADO" else "DISCONNECTED"
    val statusError get() = if (pt) "ERRO" else "ERROR"
    val diagnosticsTitle get() = if (pt) "Diagnóstico de Conexão Deriv" else "Deriv Connection Diagnostics"
    val diagStatus get() = if (pt) "Status WebSocket" else "WebSocket Status"
    val diagEndpoint get() = if (pt) "Endpoint da API" else "API Endpoint"
    val diagDiscovered get() = if (pt) "Mercados Descobertos" else "Markets Discovered"
    val diagLiveTicks get() = if (pt) "Recebendo Ticks Vivos" else "Receiving Live Ticks"
    val diagLastTick get() = if (pt) "Último Tick" else "Last Tick"
    val diagLastError get() = if (pt) "Último Erro da API" else "Exact API Error"
    val diagNoError get() = if (pt) "Nenhum erro" else "No error"
    val diagReconnect get() = if (pt) "Reconectar" else "Reconnect"
    val diagPublicNoAuth get() = if (pt) "Feed público • Sem login/token Deriv • Somente sinais" else "Public feed • No Deriv login/token • Signals only"
    val unavailableOnProvider get() = if (pt) "Indisponível no provedor" else "Unavailable on provider"
    val noLivePriceYet get() = if (pt) "Aguardando tick real..." else "Awaiting live tick..."
    val staleDataWarning get() = if (pt) "DADOS DESATUALIZADOS — Sinais acionáveis bloqueados" else "STALE DATA — Actionable signals blocked"
    val dataQuality get() = if (pt) "Qualidade de Dados" else "Data Quality"

    // Dashboard & Best Trade of the Day
    val dashboardGreeting get() = if (pt) "Painel Institucional" else "Institutional Desk"
    val activeMarkets get() = if (pt) "Mercados Ativos" else "Active Markets"
    val liveSignals get() = if (pt) "Sinais Ativos" else "Active Signals"
    val scanNow get() = if (pt) "Escanear Agora" else "Scan Now"
    val scanning get() = if (pt) "Escaneando..." else "Scanning..."
    val lastScan get() = if (pt) "Último scan" else "Last scan"
    val quickTools get() = if (pt) "Módulos do Terminal" else "Terminal Modules"
    val topOpportunities get() = if (pt) "Oportunidades Recentes" else "Latest Opportunities"
    val noSignalsYet get() = if (pt)
        "Nenhum sinal confirmado ainda. Aguarde dados reais da Deriv ou toque em Escanear Agora."
    else
        "No confirmed signals yet. Wait for live Deriv market data or tap Scan Now."
    val autoScannerActive get() = if (pt) "Scanner Auto ATIVO" else "Auto Scanner ON"
    val autoScannerPaused get() = if (pt) "Scanner Pausado" else "Scanner Paused"
    val dailyRiskBudget get() = if (pt) "Risco Diário Máx." else "Max Daily Risk"
    val referenceBalance get() = if (pt) "Saldo Referência" else "Reference Balance"
    val bestTradeTitle get() = if (pt) "MELHOR TRADE DO DIA" else "BEST TRADE OF THE DAY"
    val noValidOpportunity get() = if (pt) "NENHUMA OPORTUNIDADE VÁLIDA" else "NO VALID OPPORTUNITY"
    val noValidOpportunityBody get() = if (pt)
        "Nenhum ativo atendeu todos os critérios técnicos, MTF, regime de mercado e dados frescos."
    else
        "No instrument currently satisfies technical confirmation, MTF alignment, market regime, and fresh data."

    // Market Conditions Detector
    val marketConditionTitle get() = if (pt) "Condição de Mercado" else "Market Condition"
    fun marketConditionLabel(code: String): String = when (code) {
        "STRONG_BULLISH" -> if (pt) "Alta Forte" else "Strong Bullish"
        "STRONG_BEARISH" -> if (pt) "Baixa Forte" else "Strong Bearish"
        "SIDEWAYS" -> if (pt) "Mercado Lateral" else "Sideways Market"
        "CONSOLIDATION" -> if (pt) "Consolidação" else "Consolidation"
        "HIGH_VOLATILITY" -> if (pt) "Alta Volatilidade" else "High Volatility"
        "LOW_VOLATILITY" -> if (pt) "Baixa Volatilidade" else "Low Volatility"
        "UNSTABLE" -> if (pt) "Mercado Instável" else "Unstable Market"
        "POSSIBLE_BREAKOUT" -> if (pt) "Possível Rompimento" else "Possible Breakout"
        "FALSE_BREAKOUT" -> if (pt) "Falso Rompimento" else "False Breakout"
        "POSSIBLE_REVERSAL" -> if (pt) "Possível Reversão" else "Possible Reversal"
        else -> code
    }

    // MTF Confirmation (Core 5 Timeframes: M5, M15, M30, H1, H4)
    val mtfMatrixTitle get() = if (pt) "Confirmação Multi-Timeframe (5 TFs: M5–H4)" else "Multi-Timeframe Confirmation (5 TFs: M5–H4)"
    val shortTerm get() = if (pt) "Curto (M5)" else "Short (M5)"
    val mediumTerm get() = if (pt) "Médio (M15/M30)" else "Medium (M15/M30)"
    val longTerm get() = if (pt) "Longo (H1/H4)" else "Long (H1/H4)"
    val mtfAligned get() = if (pt) "ALINHADO" else "ALIGNED"
    val mtfPartial get() = if (pt) "PARCIAL" else "PARTIAL"
    val mtfConflicting get() = if (pt) "CONFLITANTE" else "CONFLICTING"

    // Version 3.0: SMC, Predictive Scenarios, Command Center & Reliability
    val commandCenterTitle get() = if (pt) "Centro de Comando IA v3.0" else "AI Command Center v3.0"
    val smcTitle get() = "Smart Money Concepts (SMC)"
    val smcSubtitle get() = if (pt)
        "Regras objetivas em candles fechados: BOS, CHoCH, sweeps, OBs e FVGs."
    else
        "Objective closed-candle rules: BOS, CHoCH, liquidity sweeps, OBs & FVGs."
    val smcBiasLabel get() = if (pt) "Viés Estrutural" else "Structural Bias"
    val smcOrderBlocks get() = "Order Blocks"
    val smcFvgs get() = "Fair Value Gaps"
    val smcNoEvents get() = if (pt) "Sem evento estrutural recente" else "No recent structure event"
    val scenarioTitle get() = if (pt) "Cenários Preditivos (Peso de Evidências)" else "Predictive Scenarios (Evidence Weights)"
    val evidenceWeightDisclaimer get() = if (pt)
        "Pesos relativos de evidências técnicas/estatísticas — NÃO são probabilidades de ganho."
    else
        "Relative technical/statistical evidence weights — NOT win probabilities."
    val bullWeightLabel get() = if (pt) "Alta" else "Bull"
    val bearWeightLabel get() = if (pt) "Baixa" else "Bear"
    val neutralWeightLabel get() = if (pt) "Neutro" else "Neutral"
    val uncertaintyLabel get() = if (pt) "Incerteza" else "Uncertainty"
    val regimeLabel get() = if (pt) "Regime" else "Regime"
    val conflictingEvidence get() = if (pt) "Evidências Conflitantes" else "Conflicting Evidence"
    val expectedRange get() = if (pt) "Faixa Estatística 1σ" else "1σ Expected Range"
    val invalidationLevel get() = if (pt) "Nível de Invalidação" else "Invalidation Level"
    val allMarketRankingTitle get() = if (pt) "Ranking de Oportunidades (Todos Mercados)" else "All-Market Opportunity Ranking"
    val strategyReliabilityTitle get() = if (pt) "Confiabilidade Histórica por Estratégia" else "Strategy Historical Reliability"
    val autoAtrStopLabel get() = if (pt) "Stop ATR Adaptativo (por regime)" else "Adaptive ATR Stop (by regime)"
    val riskScaledNote get() = if (pt) "Fator de Escala de Risco" else "Risk Scale Factor"
    val regimePulseTitle get() = if (pt) "Pulso de Regime & SMC" else "Regime & SMC Pulse"
    val reliabilityNote get() = if (pt)
        "Baseado em amostra fechada real (< 10 = dados insuficientes)."
    else
        "Based on real closed-signal sample (< 10 = insufficient data)."

    // Charts
    val chartsTitle get() = if (pt) "Gráficos em Tempo Real" else "Live Charts"
    val showLevels get() = if (pt) "Entrada/SL/TP" else "Entry/SL/TP"
    val chartEmpty get() = if (pt)
        "Aguardando candles históricos validados da Deriv..."
    else
        "Waiting for validated historical candles from Deriv..."
    val livePrice get() = if (pt) "Preço Atual" else "Live Price"

    // Signals & Breakdown
    val signalsTitle get() = if (pt) "Sinais de IA" else "AI Signals"
    val entry get() = if (pt) "Entrada" else "Entry"
    val originalEntry get() = if (pt) "Entrada Fixa" else "Fixed Entry"
    val entryZone get() = if (pt) "Zona de Entrada" else "Entry Zone"
    val strategyVersion get() = if (pt) "Estratégia" else "Strategy"
    val verifiedDataBadge get() = if (pt) "DADOS VERIFICADOS" else "VERIFIED DATA"
    val provisionalBadge get() = if (pt) "PROVISÓRIO" else "PROVISIONAL"
    val confirmedBadge get() = if (pt) "CONFIRMADO" else "CONFIRMED"
    val priceChasedNote get() = if (pt) "Preço live independente do snapshot fixo" else "Live price decoupled from fixed snapshot"
    val missingTimeframes get() = if (pt) "TFs ausentes (não fabricados)" else "Missing TFs (not fabricated)"
    val missedEntryReason get() = if (pt) "Entrada perdida" else "Missed entry"
    val invalidationReason get() = if (pt) "Invalidação" else "Invalidation"
    val stopLoss get() = if (pt) "Stop Loss" else "Stop Loss"
    val confidence get() = if (pt) "Qualidade do Setup" else "Setup Quality"
    val scoreBreakdown get() = if (pt) "Pontuação Baseada em Evidências" else "Evidence-Based Score"
    val notWinProbability get() = if (pt)
        "Pontuação de qualidade do setup — NÃO representa probabilidade de ganho."
    else
        "Setup quality score — NOT a win probability."
    val scoreTrend get() = if (pt) "Força da Tendência" else "Trend Strength"
    val scoreMomentum get() = if (pt) "Momentum RSI/MACD" else "RSI/MACD Momentum"
    val scoreStructure get() = if (pt) "Estrutura & Price Action" else "Structure & Price Action"
    val scorePattern get() = if (pt) "Padrão/Rompimento" else "Pattern/Breakout"
    val scoreVolatility get() = if (pt) "Volatilidade ATR/BB" else "ATR/BB Volatility"
    val scoreEntryQuality get() = if (pt) "Qualidade da Entrada" else "Entry Quality"
    val scoreRiskReward get() = if (pt) "Risco/Retorno" else "Risk/Reward"
    val scoreMtf get() = if (pt) "Confirmação MTF" else "MTF Confirmation"

    // Scanner
    val scannerTitle get() = if (pt) "Scanner Multi-Mercados" else "All-Market Scanner"
    val scanInterval get() = if (pt) "Intervalo de Scan" else "Scan Interval"
    val minConfidence get() = if (pt) "Qualidade Mínima" else "Min Setup Quality"
    val discoveredSymbols get() = if (pt) "Descoberta Dinâmica de Símbolos" else "Dynamic Symbol Discovery"
    val mtfBias get() = if (pt) "Viés MTF" else "MTF Bias"

    // Screenshot Scanner
    val screenshotTitle get() = if (pt) "Scanner de Print AI" else "AI Screenshot Scanner"
    val screenshotSubtitle get() = if (pt)
        "Envie capturas do TradingView ou Deriv para análise multimodal com Gemini Vision."
    else
        "Upload TradingView or Deriv chart screenshots for multimodal Gemini Vision analysis."
    val selectScreenshot get() = if (pt) "Selecionar Print do Gráfico" else "Select Chart Screenshot"
    val analyzeChart get() = if (pt) "Analisar com Gemini Vision" else "Analyze with Gemini Vision"
    val analyzingChart get() = if (pt) "Analisando estrutura gráfica..." else "Analyzing chart structure..."
    val compareWithLive get() = if (pt) "Comparação com Dados AO VIVO" else "Live Market Comparison"
    val visibleIndicators get() = if (pt) "Indicadores Visíveis" else "Visible Indicators"
    val supportLevels get() = if (pt) "Suportes" else "Support Levels"
    val resistanceLevels get() = if (pt) "Resistências" else "Resistance Levels"
    val priceStructure get() = if (pt) "Estrutura de Preço" else "Price Structure"
    val screenshotHistory get() = if (pt) "Análises Anteriores" else "Previous Analyses"
    val insufficientDataWarning get() = if (pt)
        "Imagem com dados insuficientes para níveis exatos de Entrada/SL/TP."
    else
        "Insufficient visual data for exact Entry/SL/TP levels."

    // Active Trades, History & Performance Tracker
    val activeTradesTitle get() = if (pt) "Monitor de Sinais Ativos" else "Active Signals Monitor"
    val signalHistoryTitle get() = if (pt) "Histórico de Sinais" else "Signal History"
    val performanceTitle get() = if (pt) "Performance dos Sinais" else "Signal Performance"
    val invalidateSignal get() = if (pt) "Cancelar" else "Cancel"
    val winRate get() = if (pt) "Taxa de Acerto" else "Win Rate"
    val profitFactor get() = if (pt) "Fator de Lucro" else "Profit Factor"
    val maxDrawdown get() = if (pt) "Drawdown Máx." else "Max Drawdown"
    val breakeven get() = if (pt) "Empates" else "Breakeven"
    val missedLabel get() = if (pt) "Perdidos" else "Missed"
    val cancelledLabel get() = if (pt) "Cancelados" else "Cancelled"
    val costAdjustedExpectancy get() = if (pt) "Expectativa Líq." else "Net Expectancy"
    val byStrategy get() = if (pt) "Por Estratégia" else "By Strategy"
    val totalClosed get() = if (pt) "Encerrados" else "Closed"
    val avgRR get() = if (pt) "R:R Médio" else "Avg R:R"
    val theoreticalNote get() = if (pt)
        "Resultados teóricos de sinais (nunca excluímos perdas). Operações reais podem variar por spread e slippage."
    else
        "Theoretical signal outcomes (losing signals are never deleted). Real executions vary due to spread and slippage."
    val noActiveTrades get() = if (pt)
        "Nenhum sinal BUY/SELL ativo monitorando ticks agora."
    else
        "No active BUY/SELL signals currently tracking live ticks."
    val noHistoryYet get() = if (pt)
        "Nenhum sinal finalizado no histórico."
    else
        "No closed signals in history yet."

    // Backtesting Engine
    val backtestTitle get() = if (pt) "Motor de Backtesting" else "Backtesting Engine"
    val backtestSubtitle get() = if (pt)
        "Teste walk-forward sem viés de futuro (look-ahead), com spread, slippage e divisão out-of-sample."
    else
        "Walk-forward historical test with zero look-ahead bias, spread/slippage assumptions, and out-of-sample split."
    val runBacktest get() = if (pt) "Executar Backtest" else "Run Backtest"
    val spreadLabel get() = if (pt) "Spread (pontos)" else "Spread (points)"
    val slippageLabel get() = if (pt) "Slippage (pontos)" else "Slippage (points)"
    val insufficientEvidenceWarning get() = if (pt)
        "Evidência histórica insuficiente (< 20 trades simulados). Não tire conclusões definitivas."
    else
        "Insufficient historical evidence (< 20 simulated trades). Do not draw definitive conclusions."
    val equityCurveTitle get() = if (pt) "Curva de Capital (em R)" else "Equity Curve (in R)"
    val oosWinRate get() = if (pt) "Win Rate Out-of-Sample" else "Out-of-Sample Win Rate"
    val walkForwardScore get() = if (pt) "Janelas Walk-Forward +" else "Walk-Forward + Windows"
    val strategyComparisonTitle get() = if (pt) "Comparativo Multi-Estratégia" else "Multi-Strategy Comparison"
    val assumptionsTitle get() = if (pt) "Premissas do Teste" else "Test Assumptions"
    val limitationsTitle get() = if (pt) "Limitações & Riscos" else "Limitations & Caveats"

    // Demo Trading Simulator
    val demoTitle get() = if (pt) "Simulador Demo Virtual" else "Demo Trading Simulator"
    val demoBadge get() = if (pt) "CONTA VIRTUAL • SEM ORDENS REAIS" else "VIRTUAL ACCOUNT • NO REAL ORDERS"
    val virtualBalance get() = if (pt) "Saldo Virtual" else "Virtual Balance"
    val simulateBuy get() = if (pt) "Simular BUY" else "Simulate BUY"
    val simulateSell get() = if (pt) "Simular SELL" else "Simulate SELL"
    val closeDemoTrade get() = if (pt) "Fechar" else "Close"
    val floatingPnl get() = if (pt) "P&L Flutuante" else "Floating P&L"
    val openDemoPositions get() = if (pt) "Posições Virtuais Abertas" else "Open Virtual Positions"
    val demoHistory get() = if (pt) "Histórico Demo" else "Demo History"
    val noDemoTrades get() = if (pt) "Nenhuma operação demo aberta." else "No open virtual demo trades."

    // Risk Management
    val riskTitle get() = if (pt) "Gestão de Risco" else "Risk Management"
    val riskSubtitle get() = if (pt)
        "Calculadora conservadora otimizada para bancas de $10 a $50."
    else
        "Conservative calculator tailored for $10–$50 reference accounts."
    val accountBalanceLabel get() = if (pt) "Saldo da Conta (USD)" else "Account Balance (USD)"
    val riskPerTradeLabel get() = if (pt) "Risco por Operação (%)" else "Risk per Trade (%)"
    val maxDailyLossLabel get() = if (pt) "Perda Máxima Diária (%)" else "Max Daily Loss (%)"
    val stopDistanceLabel get() = if (pt) "Distância do Stop (pontos)" else "Stop Distance (points)"
    val riskAmount get() = if (pt) "Valor em Risco" else "Amount at Risk"
    val suggestedSize get() = if (pt) "Tamanho / Stake Sugerido" else "Suggested Size / Stake"
    val maxDailyLossAmount get() = if (pt) "Limite Diário de Perda" else "Daily Loss Cap"
    val activeExposure get() = if (pt) "Exposição Sinais Ativos" else "Active Signals Exposure"
    val excessiveRiskWarning get() = if (pt)
        "RISCO EXCESSIVO: exposição ativa somada ultrapassa seu limite diário seguro."
    else
        "EXCESSIVE RISK: combined active exposure exceeds your safe daily loss cap."
    val minStakeWarning get() = if (pt)
        "Atenção: risco calculado abaixo do lote/stake mínimo do ativo na corretora."
    else
        "Warning: calculated risk is below broker minimum stake/lot for this instrument."
    val potentialTargets get() = if (pt) "Retorno Potencial (TP1 / TP2 / TP3)" else "Potential Targets (TP1 / TP2 / TP3)"
    val contractSpecVerified get() = if (pt) "Especificação do contrato validada" else "Contract specification validated"
    val saveRiskProfile get() = if (pt) "Salvar Perfil de Risco" else "Save Risk Profile"

    // Smart Notifications
    val notificationsTitle get() = if (pt) "Alertas Inteligentes" else "Smart Alerts"
    val markAllRead get() = if (pt) "Marcar lidas" else "Mark all read"
    val enableSystemAlerts get() = if (pt) "Permitir Notificações Android" else "Enable Android Notifications"
    val alertPermissionGranted get() = if (pt) "Permissão concedida" else "Permission granted"
    val alertPermissionDenied get() = if (pt) "Permissão desativada nas configurações" else "Permission disabled in system settings"
    val soundAlerts get() = if (pt) "Alerta Sonoro" else "Sound Alert"
    val vibrationAlerts get() = if (pt) "Vibração" else "Vibration"
    val quietHours get() = if (pt) "Horário Silencioso" else "Quiet Hours"
    val alertThreshold get() = if (pt) "Qualidade Mínima para Alerta" else "Min Alert Quality"
    val noNotifications get() = if (pt) "Nenhum alerta registrado ainda." else "No alerts recorded yet."

    // Settings & Language
    val settingsTitle get() = if (pt) "Configurações" else "Settings"
    val languageTitle get() = if (pt) "Seleção de Idioma" else "Language Selection"
    val languageSubtitle get() = if (pt)
        "Escolha o idioma de todo o terminal, sinais e notificações."
    else
        "Choose the language for the entire terminal, signals, and notifications."
    val providerStatus get() = if (pt) "Provedor de Dados" else "Data Provider"
    val adminPanelLink get() = if (pt) "Painel Super Admin" else "Super Admin Panel"
    val signOut get() = if (pt) "Sair da Conta" else "Sign Out"
    val version get() = if (pt) "Versão 3.0.0 • AI Predictive Intelligence" else "Version 3.0.0 • AI Predictive Intelligence"

    // Admin Screens
    val adminLoginTitle get() = if (pt) "Acesso Super Admin" else "Super Admin Access"
    val adminLoginSubtitle get() = if (pt)
        "Verificação segura de função no servidor. Apenas contas autorizadas acessam a administração."
    else
        "Server-verified role check. Only authorized administrator accounts may enter."
    val adminAuthorizedBadge get() = if (pt) "SUPER ADMIN VERIFICADO" else "VERIFIED SUPER ADMIN"
    val adminDeniedMsg get() = if (pt)
        "Acesso negado. Sua conta Google atual não possui privilégios de Super Admin."
    else
        "Access denied. Your current Google account does not have Super Admin privileges."
    val openAdminDashboard get() = if (pt) "Abrir Painel Admin" else "Open Admin Dashboard"
    val adminDashboardTitle get() = if (pt) "Super Admin Dashboard" else "Super Admin Dashboard"
    val userManagementTitle get() = if (pt) "Gestão de Usuários" else "User Management"
    val totalUsers get() = if (pt) "Usuários" else "Users"
    val totalSignalsMonitored get() = if (pt) "Sinais" else "Signals"
    val globalScannerConfig get() = if (pt) "Scanner Global" else "Global Scanner"
    val globalMarketsControl get() = if (pt) "Controle de Mercados" else "Markets Control"
    val auditLogsTitle get() = if (pt) "Logs de Auditoria" else "Audit Logs"
    val maintenanceMode get() = if (pt) "Modo Manutenção" else "Maintenance Mode"
    val backendHealth get() = if (pt) "Saúde do Backend & APIs" else "Backend & API Health"
    val activate get() = if (pt) "Ativar" else "Activate"
    val deactivate get() = if (pt) "Desativar" else "Deactivate"
}
