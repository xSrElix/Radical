package com.l2jmega.gameserver.handler.voicedcommandhandlers;

import com.l2jmega.gameserver.donationmanager.DonationManager;
import com.l2jmega.gameserver.handler.IVoicedCommandHandler;
import com.l2jmega.gameserver.model.actor.instance.Player;

public class VoicedPix implements IVoicedCommandHandler 
{
	private static final String[] VOICED_COMMANDS =
	{
		"pix"
	};
	
	@Override
	public boolean useVoicedCommand(String command, Player activeChar, String params)
	{
		DonationManager.getInstance().showIndexWindow(activeChar);
		
		return false;
	}

	@Override
	public String[] getVoicedCommandList()
	{
		return VOICED_COMMANDS;
	}
}
