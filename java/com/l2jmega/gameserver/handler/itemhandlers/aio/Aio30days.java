package com.l2jmega.gameserver.handler.itemhandlers.aio;

import com.l2jmega.Config;
import com.l2jmega.gameserver.handler.IItemHandler;
import com.l2jmega.gameserver.handler.admincommandhandlers.AdminAiox;
import com.l2jmega.gameserver.instancemanager.AioManager;
import com.l2jmega.gameserver.model.actor.Playable;
import com.l2jmega.gameserver.model.actor.instance.Player;
import com.l2jmega.gameserver.model.item.instance.ItemInstance;
import com.l2jmega.gameserver.network.serverpackets.ExShowScreenMessage;

import java.sql.Date;
import java.text.SimpleDateFormat;
import java.util.concurrent.TimeUnit;

public class Aio30days implements IItemHandler
{
	private static final int DAYS = 30;

	@Override
	public void useItem(Playable playable, ItemInstance item, boolean forceUse)
	{
		if (!(playable instanceof Player) || !Config.ENABLE_AIO_SYSTEM)
			return;

		final Player activeChar = (Player) playable;
		if (activeChar.isInOlympiadMode())
		{
			activeChar.sendMessage("SYS: Voce nao pode fazer isso.");
			return;
		}
		if (activeChar.isAioEterno())
		{
			activeChar.sendMessage("SYS: Voce ja possui AIO Eterno.");
			return;
		}

		final boolean wasAio = AioManager.getInstance().hasAioPrivileges(activeChar.getObjectId());
		final long addMs = TimeUnit.DAYS.toMillis(DAYS);
		playable.destroyItem("Consume", item.getObjectId(), 1, null, false);

		if (wasAio)
			AioManager.getInstance().updateAio(activeChar.getObjectId(), addMs);
		else
			AioManager.getInstance().addAio(activeChar.getObjectId(), System.currentTimeMillis() + addMs);

		final long duration = AioManager.getInstance().getAioDuration(activeChar.getObjectId());
		final String formatted = new SimpleDateFormat("dd MMM, HH:mm").format(new Date(duration));
		activeChar.sendPacket(new ExShowScreenMessage("Your Aio privileges ends at " + formatted + ".", 10000));
		activeChar.sendMessage("Your Aio privileges ends at " + formatted + ".");

		if (!wasAio)
		{
			if (Config.CHANGE_AIO_NAME)
				AdminAiox.nameChanger("[AIO]", activeChar);
			if (Config.ALLOW_AIO_NCOLOR)
				activeChar.getAppearance().setNameColor(Config.AIO_NCOLOR);
			if (Config.ALLOW_AIO_TCOLOR)
				activeChar.getAppearance().setTitleColor(Config.AIO_TCOLOR);
			activeChar.getStat().addExp(activeChar.getStat().getExpForLevel(81));
		}

		activeChar.broadcastUserInfo();
	}
}
