package com.l2jmega.gameserver.handler.itemhandlers.custom;

import com.l2jmega.Config;
import com.l2jmega.commons.random.Rnd;

import com.l2jmega.gameserver.data.ItemTable;
import com.l2jmega.gameserver.handler.IItemHandler;
import com.l2jmega.gameserver.model.Announcement;
import com.l2jmega.gameserver.model.actor.Playable;
import com.l2jmega.gameserver.model.actor.instance.Player;
import com.l2jmega.gameserver.model.holder.RewardHolder;
import com.l2jmega.gameserver.model.item.instance.ItemInstance;
import com.l2jmega.gameserver.network.serverpackets.MagicSkillUse;

public class RandomBox implements IItemHandler
{
    @Override
    public void useItem(Playable playable, ItemInstance item, boolean forceUse)
    {
        if (!(playable instanceof Player player))
            return;

        if (!Config.RANDOM_BOX_ENABLED)
        {
            player.sendMessage("Sistema de Random Box desativado.");
            return;
        }

        var rewards = Config.RANDOM_BOX_REWARDS.get(item.getItemId());
        if (rewards == null || rewards.isEmpty())
        {
            player.sendMessage("Esta caixa não tem recompensas configuradas.");
            return;
        }

        boolean ganhouAlgo = false;
        boolean ganhouRaro = false;
        String itemRaroNome = "";

        for (RewardHolder r : rewards)
        {
            if (Rnd.get(10000) < r.getRewardChance()) // 10000 = duas casas decimais
            {
                int amount = Rnd.get(r.getMin(), r.getMax());
                player.addItem("RandomBox", r.getRewardId(), amount, player, true);
                ganhouAlgo = true;

                // Item com menos de 1% de chance
                if ((r.getRewardChance() / 100.0) < 1.0)
                {
                    ganhouRaro = true;
                    itemRaroNome = ItemTable.getInstance().getTemplate(r.getRewardId()).getName();
                }
            }
        }

        // Consome a caixa
        player.destroyItem("RandomBox", item, 1, player, true);
        player.broadcastPacket(new MagicSkillUse(player, player, 2024, 1, 1, 0));

        // Mensagem pro player
        if (!ganhouAlgo)
            player.sendMessage("Que azar total... a caixa veio vazia!");
        else if (ganhouRaro)
            player.sendMessage("VOCÊ TIROU UM ITEM LENDÁRIO! O SERVIDOR INTEIRO VIU!");

        // ANÚNCIO GLOBAL ÉPICO (só se for < 1%)
        if (ganhouRaro)
        {
            Announcement.Announce("▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬");
            Announcement.Announce("✸ l MILAGRE ACONTECEU NO SERVIDOR ✸");
            Announcement.Announce("" + player.getName() + " acabou de ganhar:");
            Announcement.Announce("✦ " + itemRaroNome + " (de uma Random Box!)");
            Announcement.Announce("▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬");
            
            // Opcional: som de evento + tela piscando
            Announcement.SelfAnnounceScreen("" + player.getName() + " ganhou " + itemRaroNome + " na Random Box!");
        }
    }
}