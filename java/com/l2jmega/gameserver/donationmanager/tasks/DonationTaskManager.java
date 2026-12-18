package com.l2jmega.gameserver.donationmanager.tasks;

import com.l2jmega.gameserver.donationmanager.DonationManager;
import com.l2jmega.gameserver.donationmanager.purchase.Purchase;
import com.l2jmega.gameserver.donationmanager.purchase.PurchaseStatus;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import com.l2jmega.commons.concurrent.ThreadPool;

public class DonationTaskManager implements Runnable
{
	private final Set<Purchase> _list = ConcurrentHashMap.newKeySet();

	protected DonationTaskManager()
	{
		ThreadPool.scheduleAtFixedRate(this, 10000, 10000);
	}

	public void add(Purchase p)
	{
		_list.add(p);
	}

	public void remove(Purchase p)
	{
		_list.remove(p);
	}

	@Override
	public void run()
	{
		if (_list.isEmpty())
			return;

		for (Purchase purchase : _list)
		{
			// Voltamos depois
			if (purchase.isBusy())
				continue;
			
			// Essa compra não irá expirar mais
			if (purchase.getStatus() != PurchaseStatus.WAITING && purchase.getStatus() != PurchaseStatus.CREATED && purchase.getStatus() != PurchaseStatus.PENDING)
			{
				_list.remove(purchase);
				continue;
			}

			if (purchase.timeExpired())
			{
				// Essa compra pode ter sido paga e o player ainda não checou o status dela
				// Não removemos da task porque se sua execução for bloqueada, tentaremos novamente
				if (purchase.getPaymentId() != null || purchase.getMpPreferenceId() != null || purchase.getPaypalInvoiceId() != null)
				{
					purchase.changeStatus(PurchaseStatus.FINISHING);
					purchase.getPaymentHandler().checkPurchase(purchase);
					continue;
				}

				DonationManager.getInstance().deleteOrExpire(purchase);
				_list.remove(purchase);
			}
		}
	}

	public static final DonationTaskManager getInstance()
	{
		return SingletonHolder.INSTANCE;
	}

	private static class SingletonHolder
	{
		protected static final DonationTaskManager INSTANCE = new DonationTaskManager();
	}
}
