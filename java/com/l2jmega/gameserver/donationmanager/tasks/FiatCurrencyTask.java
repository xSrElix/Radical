package com.l2jmega.gameserver.donationmanager.tasks;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.l2jmega.Config;
import com.l2jmega.gameserver.donationmanager.CurrencyManager;
import com.l2jmega.gameserver.donationmanager.purchase.PaymentMethod;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import com.l2jmega.commons.concurrent.ThreadPool;
import com.l2jmega.commons.logging.CLogger;

public class FiatCurrencyTask implements Runnable
{
	private static final CLogger LOGGER = new CLogger(FiatCurrencyTask.class.getName());

	protected FiatCurrencyTask()
	{
		// A cada 20 minutos, 2 requisições (1 mp, 1 paypal) = 6 por hora
		// 6*24*31 = 4464
		final long delay = Math.max(TimeUnit.MINUTES.toMillis(20), Math.min(TimeUnit.MINUTES.toMillis(Config.DONATION_CURRENCY_TASK_INTERVAL), TimeUnit.HOURS.toMillis(2)));
		ThreadPool.scheduleAtFixedRate(this, 5000, delay);
	}

	@Override
	public void run()
	{
		for (PaymentMethod pm : PaymentMethod.values())
		{
			if (!Config.DONATION_ENABLED)
				break;

			if (pm == PaymentMethod.BINANCE || pm.getAltCurrencies() == null)
				continue;

			// Caso uma API falhe, tentamos a outra
			final boolean beacon = !Config.DONATION_CURRENCY_CB_API_KEY.isEmpty();

			try
			{
				if (beacon)
					updateCurrencyBeacon(pm);
				else if (Config.DONATION_CURRENCY_AWESOMEAPI)
					updateAwesomeApi(pm);
				else
					LOGGER.warn("Nenhum serviço de câmbio de moedas fiat foi ativado. Por favor, verifique seu arquivo de configuração.");
			}
			catch (Exception e)
			{
				LOGGER.warn("Falha ao consultar a cotação de moedas através do {}.", e, beacon ? "CurrencyBeacon" : "AwesomeAPI");

				try
				{
					if (beacon)
					{
						LOGGER.warn("Tentando o AwesomeAPI como alternativa.");
						updateAwesomeApi(pm);
					}
				}
				catch (Exception e2)
				{
					LOGGER.warn("Nenhuma API de currency exchange está funcionando. Os últimos valores serão utilizados (caso existam).", e2);
				}
			}
		}
	}

	private static void updateCurrencyBeacon(PaymentMethod pm) throws IOException, InterruptedException
	{
		final String url = String.format("https://api.currencybeacon.com/v1/latest?api_key=%s&base=%s&symbols=%s", Config.DONATION_CURRENCY_CB_API_KEY, pm.getMainCurrency(), String.join(",", pm.getAltCurrencies()));
		final HttpRequest request = HttpRequest.newBuilder()
			.uri(URI.create(url))
			.GET()
			.build();

		final HttpResponse<String> response = CurrencyManager.getInstance().getHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
		final Gson gson = new Gson();
		final JsonObject jsonObject = gson.fromJson(response.body(), JsonObject.class);
		final JsonObject rates = jsonObject.getAsJsonObject("response").getAsJsonObject("rates");

		for (String currency : pm.getAltCurrencies())
		{
			final BigDecimal rate = rates.get(currency).getAsBigDecimal();
			CurrencyManager.getInstance().setExchangeRate(pm.getMainCurrency() + currency, rate, false);
		}
	}

	private static void updateAwesomeApi(PaymentMethod pm) throws IOException, InterruptedException
	{
		// https://economia.awesomeapi.com.br/last/USD-BRL,EUR-BRL
		final String conversions = Arrays.stream(pm.getAltCurrencies()).map(c -> pm.getMainCurrency() + "-" + c).collect(Collectors.joining(","));
		final String url = "https://economia.awesomeapi.com.br/last/" + conversions;
		final HttpRequest request = HttpRequest.newBuilder()
			.uri(URI.create(url))
			.GET()
			.build();

		final HttpResponse<String> response = CurrencyManager.getInstance().getHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
		final Gson gson = new Gson();
		final JsonObject jsonObject = gson.fromJson(response.body(), JsonObject.class);

		for (String currency : conversions.replace("-", "").split(","))
		{
			final BigDecimal rate = jsonObject.getAsJsonObject(currency).get("high").getAsBigDecimal();
			CurrencyManager.getInstance().setExchangeRate(pm.getMainCurrency() + currency, rate, false);
		}
	}

	public static FiatCurrencyTask getInstance()
	{
		return SingletonHolder.INSTANCE;
	}

	private static class SingletonHolder
	{
		protected static final FiatCurrencyTask INSTANCE = new FiatCurrencyTask();
	}
}
