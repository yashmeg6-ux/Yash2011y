package com.example

import com.example.app.AppConfigConstants
import com.example.core.data.ConnectionStatus
import com.example.core.data.Timeframe
import com.example.core.deriv.DerivWebSocketClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DerivWebSocketClientTest {

    @Test
    fun usesOfficialPublicV1EndpointWithoutAuth() {
        assertEquals(
            "wss://api.derivws.com/trading/v1/options/ws/public",
            AppConfigConstants.DERIV_WS_URL
        )
        assertFalse(AppConfigConstants.DERIV_WS_URL.contains("app_id"))
        assertFalse(AppConfigConstants.DERIV_WS_URL.contains("token"))
    }

    @Test
    fun activeSymbolsRequestMatchesExactSpec() {
        val req = DerivWebSocketClient.buildActiveSymbolsRequest()
        assertEquals("brief", req.getString("active_symbols"))
        assertEquals(1, req.getInt("req_id"))
        assertEquals(2, req.length())
    }

    @Test
    fun tickSubscribePayloadIsSignalsOnlyAndNoOrderFields() {
        val req = DerivWebSocketClient.buildTickSubscribeRequest("R_75", 7)
        assertEquals("R_75", req.getString("ticks"))
        assertEquals(1, req.getInt("subscribe"))
        assertEquals(7, req.getInt("req_id"))
        assertFalse(req.has("buy"))
        assertFalse(req.has("sell"))
        assertFalse(req.has("order"))
        assertFalse(req.has("authorize"))
    }

    @Test
    fun parsesV1ActiveSymbolsStrictlyWithoutInventingMissingSymbols() {
        val client = DerivWebSocketClient()
        assertTrue(client.markets.value.isEmpty())

        val payload = """
            {
              "msg_type": "active_symbols",
              "req_id": 1,
              "active_symbols": [
                {
                  "underlying_symbol": "R_75",
                  "underlying_symbol_name": "Volatility 75 Index",
                  "market": "synthetic_index",
                  "submarket": "random_index",
                  "exchange_is_open": 1,
                  "is_trading_suspended": 0,
                  "pip_size": 0.0001
                },
                {
                  "underlying_symbol": "frxXAUUSD",
                  "underlying_symbol_name": "Gold/USD",
                  "market": "commodities",
                  "submarket": "metals",
                  "exchange_is_open": 0,
                  "is_trading_suspended": 0,
                  "pip_size": 0.01
                }
              ]
            }
        """.trimIndent()

        client.parseMessageForTest(payload)
        assertEquals(2, client.markets.value.size)
        assertEquals(2, client.diagnostics.value.discoveredMarketsCount)
        assertEquals(0, client.diagnostics.value.liveTickMarketsCount)
        assertTrue(client.markets.value.none { it.symbol == "1HZ200V" })

        val r75 = client.markets.value.first { it.symbol == "R_75" }
        assertEquals("Volatility 75 Index", r75.displayName)
        assertTrue(r75.available && r75.marketOpen)
        assertFalse(r75.receivingLiveTicks)
        assertEquals(0.0001, r75.pipSize, 0.000001)

        val gold = client.markets.value.first { it.symbol == "frxXAUUSD" }
        assertTrue(gold.available)
        assertFalse(gold.marketOpen)
    }

    @Test
    fun candlesDoNotFakeLiveTicksButLiveTicksUpdateDiagnostics() {
        val client = DerivWebSocketClient()
        client.parseMessageForTest(
            """
            {"msg_type":"active_symbols","req_id":1,"active_symbols":[
              {"underlying_symbol":"R_75","underlying_symbol_name":"Volatility 75 Index","market":"synthetic_index","submarket":"random_index","exchange_is_open":1,"is_trading_suspended":0,"pip_size":0.0001}
            ]}
            """.trimIndent()
        )

        client.parseMessageForTest(
            """
            {"msg_type":"candles","req_id":10,"echo_req":{"ticks_history":"R_75","granularity":900},"candles":[
              {"epoch":1798624800,"open":43100.0,"high":43200.0,"low":43050.0,"close":43150.0}
            ]}
            """.trimIndent()
        )
        assertEquals(1, client.getCandles("R_75", Timeframe.M15).size)
        assertEquals(0, client.diagnostics.value.liveTickMarketsCount)
        assertNull(client.diagnostics.value.lastTickEpochMs)
        assertTrue(client.isSymbolStale("R_75"))

        client.parseMessageForTest(
            """
            {"msg_type":"tick","req_id":11,"subscription":{"id":"sub-123"},"tick":{
              "symbol":"R_75","quote":43165.5,"epoch":1798625000,"id":"sub-123","pip_size":4
            }}
            """.trimIndent()
        )
        val r75 = client.markets.value.first { it.symbol == "R_75" }
        assertTrue(r75.receivingLiveTicks)
        assertEquals(43165.5, r75.lastPrice ?: 0.0, 0.001)
        assertEquals(1, client.diagnostics.value.liveTickMarketsCount)
        assertNotNull(client.diagnostics.value.lastTickEpochMs)
        assertFalse(client.isSymbolStale("R_75"))
    }

    @Test
    fun capturesExactApiErrorAndMarksSymbolUnavailable() {
        val client = DerivWebSocketClient()
        client.parseMessageForTest(
            """
            {"msg_type":"active_symbols","req_id":1,"active_symbols":[
              {"underlying_symbol":"R_75","underlying_symbol_name":"Volatility 75 Index","market":"synthetic_index","submarket":"random_index","exchange_is_open":1,"is_trading_suspended":0,"pip_size":0.0001}
            ]}
            """.trimIndent()
        )
        client.parseMessageForTest(
            """
            {"error":{"code":"MarketIsClosed","message":"This market is presently closed."},"echo_req":{"ticks_history":"R_75"},"req_id":15}
            """.trimIndent()
        )
        val err = client.diagnostics.value.lastErrorMessage
        assertNotNull(err)
        assertTrue(err!!.contains("MarketIsClosed"))
        assertTrue(err.contains("presently closed"))
        val r75 = client.markets.value.first { it.symbol == "R_75" }
        assertFalse(r75.available)
        assertFalse(r75.marketOpen)
    }

    @Test
    fun scanningStatusNeverOverridesDisconnectedOrError() {
        val client = DerivWebSocketClient()
        assertEquals(ConnectionStatus.DISCONNECTED, client.connectionStatus.value)
        client.setScanning(true)
        assertEquals(ConnectionStatus.DISCONNECTED, client.connectionStatus.value)
    }
}
