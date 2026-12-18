package com.l2jmega.gameserver.donationmanager.tasks;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.l2jmega.Config;
import com.l2jmega.gameserver.donationmanager.CurrencyManager;
import com.l2jmega.gameserver.donationmanager.DonationManager;
import com.l2jmega.gameserver.donationmanager.purchase.PaymentMethod;

import java.math.BigDecimal;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import com.l2jmega.commons.concurrent.ThreadPool;
import com.l2jmega.commons.logging.CLogger;

public class CryptoCurrencyTask implements Runnable
{
	private static final CLogger LOGGER = new CLogger(CryptoCurrencyTask.class.getName());
	
	protected CryptoCurrencyTask()
	{
	    // 🔥 DESATIVA A TASK SE BINANCE ESTÁ OFF
	    if (!Config.DONATION_BINANCE_PAY) {
	        return;  // ← NÃO agenda nada!
	    }

	    final long delay = Math.max(TimeUnit.MINUTES.toMillis(1), 
	                               Math.min(TimeUnit.MINUTES.toMillis(Config.DONATION_BINANCE_CURRENCY_TASK_INTERVAL), 
	                                        TimeUnit.MINUTES.toMillis(60)));
	    ThreadPool.scheduleAtFixedRate(this, 5000, delay);
	}
	
	@Override
	public void run()
	{
		update(PaymentMethod.valueOf("BINANCE").getAllCurrencies(), null, 0);
	}
	
	public void search(int playerId, String search)
	{
		update(null, search, playerId);
	}
	
	@SuppressWarnings("resource")
	private static void update(List<String> pmCurrencies, String playerSearch, int playerId)
	{
	    try
	    {
	        final List<String> currencies = playerSearch == null ? pmCurrencies : List.of(playerSearch);
	        if (currencies == null || currencies.isEmpty()) {
	            return;
	        }

	        final String symbols = currencies.stream()
	            .map(c -> "\"" + c + Config.DONATION_BINANCE_FIAT_CURRENCY + "\"")
	            .collect(Collectors.joining(",", "[", "]"));

	        final HttpRequest request = HttpRequest.newBuilder()
	            .uri(URI.create("https://api.binance.com/api/v3/ticker/price?symbols=" + URLEncoder.encode(symbols, StandardCharsets.UTF_8)))
	            .header("User-Agent", "L2jMega-Donation/1.0")
	            .build();

	        final HttpResponse<String> response = CurrencyManager.getInstance().getHttpClient().send(request, HttpResponse.BodyHandlers.ofString());

	        if (response.statusCode() != 200) {
	            LOGGER.warn("Binance API: Erro HTTP {} - {}", response.statusCode(), response.body());
	            return;
	        }

	        JsonElement root = JsonParser.parseString(response.body());
	        if (!root.isJsonArray()) {
	            LOGGER.warn("Binance: Resposta não é um array JSON. Corpo: {}", response.body());
	            return;
	        }

	        JsonArray jsonArray = root.getAsJsonArray();
	        for (JsonElement element : jsonArray) {
	            if (!element.isJsonObject()) continue;

	            JsonObject obj = element.getAsJsonObject();
	            String symbol = obj.get("symbol").getAsString();
	            BigDecimal price = obj.get("price").getAsBigDecimal();

	            CurrencyManager.getInstance().setExchangeRate(symbol, price, true);
	        }

	        LOGGER.info("Cotações Binance atualizadas com sucesso: {} moedas.", jsonArray.size());
	    }
	    catch (Exception e)
	    {
	        if (playerSearch == null) {
	            LOGGER.warn("Falha ao consultar cotações da Binance. Usando valores antigos (se existirem).", e);
	        } else {
	            LOGGER.warn("Falha ao buscar cotação para '{}' na Binance.", playerSearch, e);
	        }
	    }
	    finally
	    {
	        if (playerId != 0 && playerSearch != null)
	            DonationManager.getInstance().onSearchCrypto(playerId, playerSearch);
	    }
	}
	
	public static CryptoCurrencyTask getInstance()
	{
		return SingletonHolder.INSTANCE;
	}

	private static class SingletonHolder
	{
		protected static final CryptoCurrencyTask INSTANCE = new CryptoCurrencyTask();
	}
}
