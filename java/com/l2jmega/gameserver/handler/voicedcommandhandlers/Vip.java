package com.l2jmega.gameserver.handler.voicedcommandhandlers;

import com.l2jmega.gameserver.handler.IVoicedCommandHandler;
import com.l2jmega.gameserver.instancemanager.VIPINFO;
import com.l2jmega.gameserver.model.actor.instance.Player;
import com.l2jmega.commons.concurrent.ThreadPool;

public class Vip implements IVoicedCommandHandler
{
    private static final String[] COMMANDS = { "vip" };

    @Override
    public boolean useVoicedCommand(String command, Player activeChar, String params)
    {
        ThreadPool.execute(new VIPINFO(activeChar));
        return true;
    }

    @Override
    public String[] getVoicedCommandList()
    {
        return COMMANDS;
    }
}