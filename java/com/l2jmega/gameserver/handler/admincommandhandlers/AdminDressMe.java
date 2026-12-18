package com.l2jmega.gameserver.handler.admincommandhandlers;

import com.l2jmega.gameserver.data.xml.DressMeData;
import com.l2jmega.gameserver.handler.IAdminCommandHandler;
import com.l2jmega.gameserver.model.actor.instance.Player;

public class AdminDressMe implements IAdminCommandHandler
{
    private static final String[] ADMIN_COMMANDS = { "admin_reload_dressme" };

    @Override
    public boolean useAdminCommand(String command, Player activeChar)
    {
        if (command.equals("admin_reload_dressme"))
        {
            DressMeData.getInstance().reload();
            activeChar.sendMessage("DressMe reloaded.");
            return true;
        }
        return false;
    }

    @Override
    public String[] getAdminCommandList()
    {
        return ADMIN_COMMANDS;
    }
}