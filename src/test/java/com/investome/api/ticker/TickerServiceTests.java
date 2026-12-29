package com.investome.api.ticker;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class TickerServiceTests {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void chartFallbackUsesPreviousTradingDayCloseNotFiveDayChartPreviousClose() throws Exception {
        // Shape mirrors Yahoo's 5d chart response for 005930.KS on 2026-12-29:
        // meta has no previousClose, chartPreviousClose is the close from five trading days ago.
        JsonNode result = objectMapper.readTree("""
                {
                  "meta": {
                    "symbol": "005930.KS",
                    "regularMarketPrice": 181100.0,
                    "chartPreviousClose": 185600.0,
                    "regularMarketTime": 1798525812
                  },
                  "timestamp": [1797897600, 1797984000, 1798070400, 1798416000, 1798502400],
                  "indicators": {
                    "quote": [{
                      "close": [178900.0, 180800.0, 183700.0, 178700.0, 181100.0]
                    }]
                  }
                }
                """);

        TickerResponse.IndexTicker ticker = TickerService.parseChartTicker(result);

        assertEquals(181100.0, ticker.getPrice(), 0.0001);
        // (181100 - 178700) / 178700 = +1.343%, the same one-day move as the KIS TOP 30 row.
        assertEquals(1.3430330162283157, ticker.getChangePct(), 0.0001);
    }

    @Test
    void chartFallbackUsesLastValidCloseBeforeCurrentSession() throws Exception {
        JsonNode result = objectMapper.readTree("""
                {
                  "meta": {
                    "symbol": "000660.KS",
                    "regularMarketPrice": 1157000.0,
                    "chartPreviousClose": 1247000.0,
                    "regularMarketTime": 1798525815
                  },
                  "timestamp": [1797897600, 1797984000, 1798070400, 1798416000, 1798502400],
                  "indicators": {
                    "quote": [{
                      "close": [1182000.0, null, 1178000.0, 1134000.0, 1157000.0]
                    }]
                  }
                }
                """);

        TickerResponse.IndexTicker ticker = TickerService.parseChartTicker(result);

        assertEquals(1157000.0, ticker.getPrice(), 0.0001);
        // (1157000 - 1134000) / 1134000 = +2.028%, instead of -7.2% against chartPreviousClose.
        assertEquals(2.0282186948853616, ticker.getChangePct(), 0.0001);
    }

    @Test
    void previousCloseFromMetaWinsWhenPresent() throws Exception {
        JsonNode result = objectMapper.readTree("""
                {
                  "meta": {
                    "regularMarketPrice": 110.0,
                    "previousClose": 100.0,
                    "chartPreviousClose": 80.0,
                    "regularMarketTime": 1000000
                  },
                  "timestamp": [900000, 1000000, 1100000],
                  "indicators": {
                    "quote": [{ "close": [90.0, 95.0, 108.0] }]
                  }
                }
                """);

        TickerResponse.IndexTicker ticker = TickerService.parseChartTicker(result);

        assertEquals(10.0, ticker.getChangePct(), 0.0001);
    }

    @Test
    void barsAfterRegularMarketTimeAreNotTreatedAsCurrentSession() throws Exception {
        JsonNode result = objectMapper.readTree("""
                {
                  "meta": {
                    "regularMarketPrice": 110.0,
                    "chartPreviousClose": 50.0,
                    "regularMarketTime": 1000000
                  },
                  "timestamp": [800000, 900000, 1000000, 1100000],
                  "indicators": {
                    "quote": [{ "close": [90.0, 95.0, 108.0, null] }]
                  }
                }
                """);

        TickerResponse.IndexTicker ticker = TickerService.parseChartTicker(result);

        // Current session bar is timestamp 1000000, so its previous close is 95.
        assertEquals(((110.0 - 95.0) / 95.0) * 100.0, ticker.getChangePct(), 0.0001);
    }

    @Test
    void changePctIsNullWhenNoPreviousCloseCanBeDerived() throws Exception {
        JsonNode result = objectMapper.readTree("""
                {
                  "meta": {
                    "regularMarketPrice": 110.0,
                    "chartPreviousClose": 50.0,
                    "regularMarketTime": 1000000
                  },
                  "timestamp": [1000000],
                  "indicators": {
                    "quote": [{ "close": [110.0] }]
                  }
                }
                """);

        TickerResponse.IndexTicker ticker = TickerService.parseChartTicker(result);

        assertEquals(110.0, ticker.getPrice(), 0.0001);
        assertNull(ticker.getChangePct());
    }
}
