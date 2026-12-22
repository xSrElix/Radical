package com.l2jmega.gameserver.taskmanager;

import com.l2jmega.Config;
import com.l2jmega.gameserver.model.actor.Creature;
import com.l2jmega.gameserver.model.actor.instance.Player;
import com.l2jmega.gameserver.model.itemcontainer.PcInventory;
import com.l2jmega.gameserver.network.serverpackets.ItemList;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.l2jmega.commons.concurrent.ThreadPool;

public class AutoGoldBar implements Runnable
{
	@Override
	public final void run()
	{
		if (_players.isEmpty())
			return;
		
		for (Map.Entry<Player, Long> entry : _players.entrySet())
		{
			final Player player = entry.getKey();
			if (player == null || (!player.isOnline() && !player.isInOfflineMode()))
			{
				_players.remove(player);
				continue;
			}
			
			if (player.getInventory().getInventoryItemCount(57, 0) >= Config.BANKING_SYSTEM_ADENA)
			{
				final PcInventory inv = player.getInventory();
				if (inv != null)
				{
					inv.reduceAdena("Goldbar", Config.BANKING_SYSTEM_ADENA, player, null);
					inv.addItem("Goldbar", Config.BANKING_SYSTEM_GOLDBAR_ID, Config.BANKING_SYSTEM_GOLDBARS, player, null);
					ThreadPool.execute(() ->
					{
						synchronized (inv)
						{
							inv.updateDatabase();
						}
					});
					player.sendPacket(new ItemList(player, false));
				}
			}
		}
	}
	
	private final Map<Player, Long> _players = new ConcurrentHashMap<>();
	
	protected AutoGoldBar()
	{
		// Run task each 3 seconds.
		ThreadPool.scheduleAtFixedRate(this, 3000, 3000);
	}
	
	public final void add(Player player)
	{
		if (player != null)
			_players.put(player, System.currentTimeMillis());
	}
	
	public final void remove(Creature player)
	{
		_players.remove(player);
	}
	
	public static final AutoGoldBar getInstance()
	{
		return SingletonHolder._instance;
	}
	
	private static class SingletonHolder
	{
		protected static final AutoGoldBar _instance = new AutoGoldBar();
	}
}