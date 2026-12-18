package com.l2jmega.gameserver.instancemanager.bossInstancedEvent;

import com.l2jmega.gameserver.handler.IVoicedCommandHandler;
import com.l2jmega.gameserver.model.actor.instance.Player;

public class BossEventCMD implements IVoicedCommandHandler
{
    private static final String[] COMMANDS = { "bossevent" };

    @Override
    public boolean useVoicedCommand(String command, Player player, String params)
    {
        BossEvent event = BossEvent.getInstance();

        if (event.getState() == BossEvent.EventState.REGISTRATION)
        {
            if (event.isRegistered(player))
            {
                event.removePlayer(player);
                player.sendMessage("Voce saiu do Boss Event.");
            }
            else
            {
                event.addPlayer(player);
                player.sendMessage("Voce entrou! Inscritos: " + event.eventPlayers.size());
            }
            return true;
        }

        // STATUS
        switch (event.getState())
        {
            case INACTIVE:
                player.sendMessage("Boss Event: Proximo em " + NextBossEvent.getTimeRemaining());
                break;
            case REGISTRATION:
                player.sendMessage("Inscricoes abertas! Digite .bossevent para entrar!");
                player.sendMessage("Inscritos: " + event.eventPlayers.size() + " jogadores");
                break;
            case FIGHTING:
                player.sendMessage("Boss Event em andamento! Boss: " + event.bossName);
                break;
            default:
                player.sendMessage("Boss Event: " + event.getState());
                break;
        }
        return true;
    }

    @Override
    public String[] getVoicedCommandList() { return COMMANDS; }
}