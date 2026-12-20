package com.l2jmega.gameserver.handler.voicedcommandhandlers;

import com.l2jmega.Config;
import com.l2jmega.commons.concurrent.ThreadPool;
import com.l2jmega.gameserver.handler.IItemHandler;
import com.l2jmega.gameserver.handler.IVoicedCommandHandler;
import com.l2jmega.gameserver.handler.ItemHandler;
import com.l2jmega.gameserver.model.actor.instance.Player;
import com.l2jmega.gameserver.model.item.instance.ItemInstance;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;
import java.util.logging.Logger;

/**
 * @author root
 * @date: 20/01/2021 at 23:15
 * Description : autocp / automp / autohp item use.
 */
public class VoicedAutoPotion implements IVoicedCommandHandler
{
	static final Logger _log = Logger.getLogger(Config.class.getName());

	private static final int ID_HEAL_CP = 5592;
	private static final int ID_HEAL_MP = 728;
	private static final int ID_HEAL_HP = 1539;

	private static final boolean ACP_ON = true;
	private static final int ACP_MIN_LVL = 0;
	private static final int ACP_HP_LVL = 70;
	private static final int ACP_CP_LVL = 70;
	private static final int ACP_MP_LVL = 70;
	private static final int ACP_MILI_SECONDS_FOR_LOOP = 1000;

	private static final boolean ACP_CP = true;
	private static final boolean ACP_MP = true;
	private static final boolean ACP_HP = true;

	public static final Map<Integer, ScheduledFuture<?>> userAcpMap = new ConcurrentHashMap<>();

	private static final String[] _voicedCommands =
	{
		"acpon",
		"acpoff"
	};

	@Override
	public boolean useVoicedCommand(String command, Player activeChar, String params)
	{
		if (activeChar == null)
			return false;

		if (command.equals("acpon"))
		{
			if (!ACP_ON)
			{
				activeChar.sendMessage("The function is disabled on the server!");
				return false;
			}
			if (activeChar._inEventCTF && activeChar._haveFlagCTF)
			{
				activeChar.sendMessage("nao e permitido usar Auto Potion Com arma Do CTF.");
				return false;
			}
			if (activeChar.isDead())
			{
				activeChar.sendMessage("nao e permitido usar Auto Potion morto.");
				return false;
			}
			if (activeChar.isInOlympiadMode())
			{
				activeChar.sendMessage("nao e permitido usar Auto Potion nas Olympiadas.");
				return false;
			}
			if (userAcpMap.containsKey(activeChar.getObjectId()))
			{
				activeChar.sendMessage("Already included!");
			}
			else
			{
				activeChar.sendMessage("Auto Potion Activated!");
				startTask(activeChar);
				activeChar.updateAutoPotionStatus(true);
				return true;
			}
		}
		else if (command.equals("acpoff"))
		{
			if (!userAcpMap.containsKey(activeChar.getObjectId()))
			{
				activeChar.sendMessage("Was not included");
			}
			else
			{
				stopAutoPotionForPlayer(activeChar);
				activeChar.sendMessage("Auto Potion Disabled!");
				activeChar.updateAutoPotionStatus(false);
			}
		}
		return false;
	}

	@Override
	public String[] getVoicedCommandList()
	{
		return _voicedCommands;
	}

	private static void startTask(Player player)
	{
		stopAutoPotionForPlayer(player);
		final ScheduledFuture<?> task = ThreadPool.scheduleAtFixedRate(new AcpHealer(player), ACP_MILI_SECONDS_FOR_LOOP, ACP_MILI_SECONDS_FOR_LOOP);
		userAcpMap.put(player.getObjectId(), task);
	}

	public static void stopAutoPotionForPlayer(Player player)
	{
		if (player == null)
			return;

		final ScheduledFuture<?> task = userAcpMap.remove(player.getObjectId());
		if (task != null)
			task.cancel(false);
	}

	public static void startAutoPotionForPlayer(Player player)
	{
		if (player == null)
			return;

		startTask(player);
		player.sendMessage("§aAuto Potion ativado automaticamente (VIP Offline Farm)");
	}

	public static class AcpHealer implements Runnable
	{
		private final Player activeChar;

		public AcpHealer(Player activeChar)
		{
			this.activeChar = activeChar;
		}

		@Override
		public void run()
		{
			try
			{
				if (activeChar == null || (!activeChar.isOnline() && !activeChar.isInOfflineMode()) || activeChar.getInventory() == null)
				{
					stopAutoPotionForPlayer(activeChar);
					return;
				}

				if (activeChar.getLevel() < ACP_MIN_LVL)
					return;

				if (activeChar.isDead() || activeChar.isAlikeDead() || activeChar.isInOlympiadMode() || (activeChar._inEventCTF && activeChar._haveFlagCTF))
					return;

				if (ACP_HP && activeChar.getMaxHp() > 0 && (activeChar.getStatus().getCurrentHp() / activeChar.getMaxHp()) * 100 < ACP_HP_LVL)
					usePotion(activeChar, ID_HEAL_HP);

				if (ACP_CP && activeChar.getMaxCp() > 0 && (activeChar.getStatus().getCurrentCp() / activeChar.getMaxCp()) * 100 < ACP_CP_LVL)
					usePotion(activeChar, ID_HEAL_CP);

				if (ACP_MP && activeChar.getMaxMp() > 0 && (activeChar.getStatus().getCurrentMp() / activeChar.getMaxMp()) * 100 < ACP_MP_LVL)
					usePotion(activeChar, ID_HEAL_MP);
			}
			catch (Exception e)
			{
				e.printStackTrace();
			}
		}

		private static void usePotion(Player player, int itemId)
		{
			final ItemInstance bottle = player.getInventory().getItemByItemId(itemId);
			if (bottle == null || bottle.getCount() <= 0 || bottle.getEtcItem() == null)
				return;

			final IItemHandler handler = ItemHandler.getInstance().getItemHandler(bottle.getEtcItem());
			if (handler != null)
				handler.useItem(player, bottle, true);
		}
	}
}