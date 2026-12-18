package com.l2jmega.gameserver.donationmanager.paymenthandlers.binance;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.l2jmega.Config;
import com.l2jmega.gameserver.donationmanager.DonationManager;
import com.l2jmega.gameserver.donationmanager.IPaymentHandler;
import com.l2jmega.gameserver.donationmanager.Mailersend;
import com.l2jmega.gameserver.donationmanager.paymenthandlers.binance.Order.Env;
import com.l2jmega.gameserver.donationmanager.paymenthandlers.binance.Order.GoodsDetail;
import com.l2jmega.gameserver.donationmanager.paymenthandlers.binance.Order.GoodsUnitAmount;
import com.l2jmega.gameserver.donationmanager.purchase.Purchase;
import com.l2jmega.gameserver.donationmanager.purchase.PurchaseStatus;
import com.l2jmega.gameserver.model.World;
import com.l2jmega.gameserver.model.actor.instance.Player;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.util.concurrent.TimeUnit;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import com.l2jmega.commons.concurrent.ThreadPool;

import org.apache.commons.codec.binary.Hex;

public class Binance implements IPaymentHandler
{
	private static final String BINANCE_PAY_URL = "https://bpay.binanceapi.com/binancepay/openapi";

	private final HttpClient _httpClient = HttpClient.newHttpClient();

	@Override
	public void reload()
	{
	}

	@Override
	public void checkPurchase(Purchase purchase)
	{
		ThreadPool.execute(() -> queryOrder(purchase));
	}

	@Override
	public void sendPurchase(Purchase purchase)
	{
		ThreadPool.execute(() -> createOrder(purchase));
	}

	@Override
	public void closePurchase(Purchase purchase)
	{
		ThreadPool.execute(() -> closeOrder(purchase));
	}
	
	@Override
	public void refund(Purchase purchase)
	{
	}

	@Override
	public void resendEmail(Purchase purchase)
	{
		purchase.logEmailSending();
		Mailersend.sendPurchaseMail(purchase);
	}

	/*
	* https://merchant.binance.com/en/docs/getting-started
	* https://developers.binance.com/docs/binance-pay/api-common
	* https://developers.binance.com/docs/derivatives/option/error-code
	*/
	private static void handleCheckResponse(Purchase p, JsonObject response)
	{
		// https://developers.binance.com/docs/binance-pay/api-order-query-v2#queryorderresult
		final String status = response.get("status").getAsString();
		switch (status)
		{
			case "EXPIRED":
			case "CANCELED":
			case "REFUNDING":
			case "REFUNDED":
			case "FULL_REFUNDED":
			case "ERROR":
				DonationManager.getInstance().onPaymentFailed(p);
				break;

			case "PENDING":
			case "INITIAL":
				if (p.getStatus() == PurchaseStatus.FINISHING)
				{
					// Não é necessário cancelar o pagamento porque já estamos na data de vencimento
					DonationManager.getInstance().inactivePurchase(p);
					return;
				}

				DonationManager.getInstance().onPaymentNotFound(p);
				break;

			case "PAID":
				if (p.getStatus() == PurchaseStatus.COMPLETED)
					return;

				// TODO não consegui testar a necessidade disso
				// mas acho que na binance não é necessário encerrar o link após o pagamento
//				if (p.getPaymentMethod() == PaymentMethod.MP_LINK)
//				{
//					p.setPaymentId(String.valueOf(payment.getId()));
//					closePurchase(p);
//				}

				DonationManager.getInstance().onCompletedPayment(p);
				break;
		}
	}

	private void handleCreateResponse(Purchase p, JsonObject response)
	{
		final Player player = World.getInstance().getPlayer(p.getPlayerId());
		p.setPaymentId(response.get("prepayId").getAsString());
		p.setQrCode(response.get("qrContent").getAsString());
		p.setLink(response.get("checkoutUrl").getAsString());
		p.changeStatus(PurchaseStatus.WAITING);
		DonationManager.getInstance().showCheckoutWindow(player, p);
		
		if (p.wantQrCode())
			DonationManager.getInstance().showQrCodeWindow(player, p);			
		else
			resendEmail(p);
	}

	/*
	* https://github.com/binance/binance-connector-java
	* src/main/java/com/binance/connector/client/utils/signaturegenerator/HmacSignatureGenerator.java
	*/
	private static String hashing(String data, String nonce, String timestamp) throws NoSuchAlgorithmException, InvalidKeyException
	{
		byte[] hmacSha256;
		final SecretKeySpec secretKeySpec = new SecretKeySpec(Config.DONATION_BINANCE_SECRET_KEY.getBytes(), "HmacSHA512");
		final Mac mac = Mac.getInstance("HmacSHA512");
		final String payload = timestamp + "\n" + nonce + "\n" + data + "\n";
		mac.init(secretKeySpec);
		hmacSha256 = mac.doFinal(payload.getBytes());
		return Hex.encodeHexString(hmacSha256).toUpperCase();
	}

	private void createOrder(Purchase purchase)
	{
		try
		{
			// Se mandarmos a moeda fiat, a binance faz a conversão para outras crypto
			// Isso não é o ideal porque o câmbio pode mudar e não ser mais o valor que foi exibido no jogo
			final Order order = new Order();
			order.env = new Env();
			order.env.terminalType = "APP";
			order.merchantTradeNo = String.valueOf(purchase.getId());
            order.orderAmount = purchase.getTotalPrice().toString();
			order.currency = purchase.getCurrency();
//			order.fiatCurrency = "BRL";
//			order.fiatAmount = "10";
			order.description = "Compra no " + Config.DONATION_SERVER_NAME;
			order.orderExpireTime = System.currentTimeMillis() + TimeUnit.MINUTES.toMillis(Config.DONATION_BINANCE_EXPIRATION_TIME);
			order.supportPayCurrency = purchase.getCurrency();

			final GoodsDetail goods = new GoodsDetail();
			goods.goodsType = "02";
			goods.goodsCategory = "6000";
			goods.referenceGoodsId = String.valueOf(purchase.getProductId());
			goods.goodsName = purchase.getProductName();
			final GoodsUnitAmount goodsUnit = new GoodsUnitAmount();
			goodsUnit.amount = purchase.getUnitPrice().doubleValue();
			goodsUnit.currency = purchase.getCurrency();
			goods.goodsUnitAmount = goodsUnit;
			order.goodsDetails = new GoodsDetail[]{goods};

			final Gson gson = new GsonBuilder().create();
			final String payload = gson.toJson(order);
			System.out.println(payload);

			final String nonce = randomString(32);
			final String timestamp = String.valueOf(System.currentTimeMillis());
			final String signature = hashing(payload, nonce, timestamp);

			final HttpRequest request = HttpRequest.newBuilder()
				.uri(URI.create(BINANCE_PAY_URL + "/v3/order"))
				.header("Content-Type", "application/json")
				.header("BinancePay-Timestamp", timestamp)
				.header("BinancePay-Nonce", nonce)
				.header("BinancePay-Certificate-SN", Config.DONATION_BINANCE_API_KEY)
				.header("BinancePay-Signature", signature)
				.POST(HttpRequest.BodyPublishers.ofString(payload))
				.build();

			final HttpResponse<String> response = _httpClient.send(request, HttpResponse.BodyHandlers.ofString());
			final JsonObject jsonObject = gson.fromJson(response.body(), JsonObject.class);
			final String queryResponse = jsonObject.get("status").getAsString();
			if (queryResponse.equals("SUCCESS"))
				handleCreateResponse(purchase, jsonObject.getAsJsonObject("data"));
			else
				DonationManager.getInstance().handleException(purchase, true);
			
			if (Config.DEVELOPER)
			{
				LOGGER.info("CREATE ORDER");
				LOGGER.info("Status Code: {}", response.statusCode());
				LOGGER.info("Response Body: {}", response.body());
			}
		}
		catch (Exception e)
		{
			DonationManager.getInstance().handleException(purchase, true);
			LOGGER.warn("Falha ao criar a Order (Binance) para a purchase #{}.", e, purchase.getId());
		}
	}

	private void queryOrder(Purchase purchase)
	{
		try
		{
//			final JsonObject jsonBody = new JsonObject();
//			jsonBody.addProperty("prepayId", purchase.getPaymentId());

			final String payload = String.format("{\"prepayId\": %s}", purchase.getPaymentId());
			final String nonce = randomString(32);
			final String timestamp = String.valueOf(System.currentTimeMillis());
			final String signature = hashing(payload, nonce, timestamp);

			final HttpRequest request = HttpRequest.newBuilder()
				.uri(URI.create(BINANCE_PAY_URL + "/v2/order/query"))
				.header("Content-Type", "application/json")
				.header("BinancePay-Timestamp", timestamp)
				.header("BinancePay-Nonce", nonce)
				.header("BinancePay-Certificate-SN", Config.DONATION_BINANCE_API_KEY)
				.header("BinancePay-Signature", signature)
				.POST(HttpRequest.BodyPublishers.ofString(payload))
				.build();

			final HttpResponse<String> response = _httpClient.send(request, HttpResponse.BodyHandlers.ofString());
			final Gson gson = new Gson();
			final JsonObject jsonObject = gson.fromJson(response.body(), JsonObject.class);
			final String queryResponse = jsonObject.get("status").getAsString();
			if (queryResponse.equals("SUCCESS"))
				handleCheckResponse(purchase, jsonObject.getAsJsonObject("data"));
			else
				DonationManager.getInstance().handleException(purchase, false);

			if (Config.DEVELOPER)
			{
				LOGGER.info("QUERY ORDER");
				LOGGER.info("Status Code: {}", response.statusCode());
				LOGGER.info("Response Body: {}", response.body());
			}
		}
		catch (Exception e)
		{
			DonationManager.getInstance().handleException(purchase, false);
			LOGGER.warn("Falha ao obter a Order (Binance) da purchase #{}.", e, purchase.getId());
		}
	}

	private void closeOrder(Purchase purchase)
	{
		try
		{
//			final JsonObject jsonBody = new JsonObject();
//			jsonBody.addProperty("prepayId", purchase.getPaymentId());

			final String payload = String.format("{\"prepayId\": %s}", purchase.getPaymentId());
			final String nonce = randomString(32);
			final String timestamp = String.valueOf(System.currentTimeMillis());
			final String signature = hashing(payload, nonce, timestamp);

			final HttpRequest request = HttpRequest.newBuilder()
				.uri(URI.create(BINANCE_PAY_URL + "/v2/order/close"))
				.header("Content-Type", "application/json")
				.header("BinancePay-Timestamp", timestamp)
				.header("BinancePay-Nonce", nonce)
				.header("BinancePay-Certificate-SN", Config.DONATION_BINANCE_API_KEY)
				.header("BinancePay-Signature", signature)
				.POST(HttpRequest.BodyPublishers.ofString(payload))
				.build();

			final HttpResponse<String> response = _httpClient.send(request, HttpResponse.BodyHandlers.ofString());
			if (Config.DEVELOPER)
			{
				LOGGER.info("CLOSE ORDER");
				LOGGER.info("Status Code: {}", response.statusCode());
				LOGGER.info("Response Body: {}", response.body());
			}
		}
		catch (Exception e)
		{
		}
	}
}
