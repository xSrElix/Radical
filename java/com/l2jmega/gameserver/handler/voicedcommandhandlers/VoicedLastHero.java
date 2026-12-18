package com.l2jmega.gameserver.handler.voicedcommandhandlers;

import com.l2jmega.Config;
import com.l2jmega.events.LastHero;
import com.l2jmega.gameserver.handler.IVoicedCommandHandler;
import com.l2jmega.gameserver.model.actor.instance.Player;

public class VoicedLastHero implements IVoicedCommandHandler
{
    private static final String[] COMMANDS = { "lhe" };

    @Override
    public boolean useVoicedCommand(String command, Player activeChar, String params)
    {
        if (params == null) return false;

        LastHero event = LastHero.getInstance();

        if (params.equalsIgnoreCase("join"))
        {
            if (event.getState() != LastHero.EventState.REGISTERING)
            {
                activeChar.sendMessage("Registration is closed.");
                return true;
            }
            if (activeChar.getLevel() < Config.LASTHERO_MIN_LEVEL || activeChar.getLevel() > Config.LASTHERO_MAX_LEVEL)
            {
                activeChar.sendMessage("Your level is not allowed.");
                return true;
            }
            if (Config.LASTHERO_ONLY_HEROES && !activeChar.isHero())
            {
                activeChar.sendMessage("Only heroes can participate.");
                return true;
            }
            if (event.isRegistered(activeChar))
            {
                activeChar.sendMessage("You are already registered.");
                return true;
            }

            event.addPlayer(activeChar);
            activeChar.sendMessage("You registered for Last Hero!");
        }
        else if (params.equalsIgnoreCase("leave"))
        {
            if (event.isRegistered(activeChar))
            {
                event.removePlayer(activeChar);
                activeChar.sendMessage("You left Last Hero event.");
            }
            else
                activeChar.sendMessage("You are not registered.");
        }

        return true;
    }

    @Override
    public String[] getVoicedCommandList()
    {
        return COMMANDS;
    }
}