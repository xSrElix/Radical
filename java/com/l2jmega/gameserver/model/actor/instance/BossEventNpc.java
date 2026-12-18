package com.l2jmega.gameserver.model.actor.instance;

import com.l2jmega.commons.random.Rnd;
import com.l2jmega.gameserver.instancemanager.bossInstancedEvent.BossEvent;
import com.l2jmega.gameserver.model.actor.Npc;
import com.l2jmega.gameserver.model.actor.ai.CtrlIntention;
import com.l2jmega.gameserver.model.actor.template.NpcTemplate;
import com.l2jmega.gameserver.network.serverpackets.*;

public class BossEventNpc extends Folk
{
    public BossEventNpc(int objectId, NpcTemplate template)
    {
        super(objectId, template);
    }

    @Override
    public void onAction(Player player)
    {
        player.setTarget(this);
        player.sendPacket(new MyTargetSelected(getObjectId(), player.getLevel() - getLevel()));
        player.sendPacket(new ValidateLocation(this));
        
        if (isAutoAttackable(player))
            player.getAI().setIntention(CtrlIntention.ATTACK, this);
        else if (!canInteract(player))
            player.getAI().setIntention(CtrlIntention.INTERACT, this);
        else
        {
            player.sendPacket(new MoveToPawn(player, this, Npc.INTERACTION_DISTANCE));
            showMainWindow(player);
        }
    }

    @Override
    public void onBypassFeedback(Player player, String command)
    {
        if (command.startsWith("register"))
        {
            if (BossEvent.getInstance().getState() != BossEvent.EventState.REGISTRATION)
            {
                player.sendMessage("Registration is closed!");
                return;
            }

            if (BossEvent.getInstance().isRegistered(player))
            {
                BossEvent.getInstance().removePlayer(player);
                player.sendMessage("You have been unregistered from Boss Event!");
            }
            else
            {
                if (BossEvent.getInstance().addPlayer(player))
                    player.sendMessage("You have been registered for Boss Event!");
                else
                    player.sendMessage("Registration failed!");
            }
            showMainWindow(player);
            return;
        }

        super.onBypassFeedback(player, command);
    }

    private void showMainWindow(Player player)
    {
        final NpcHtmlMessage html = new NpcHtmlMessage(getObjectId());
        html.setFile("data/html/mods/BossEvent.htm");
        html.replace("%npcname%", getName());
        html.replace("%regCount%", String.valueOf(BossEvent.getInstance().eventPlayers.size()));
        html.replace("%objectId%", String.valueOf(getObjectId()));
        player.sendPacket(html);
        player.sendPacket(ActionFailed.STATIC_PACKET);
    }

    @Override
    public String getHtmlPath(int npcId, int val)
    {
        return "data/html/mods/BossEvent.htm";
    }
}