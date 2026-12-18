package com.l2jmega.gameserver.handler.itemhandlers.custom;

import com.l2jmega.gameserver.data.xml.DressMeData;
import com.l2jmega.gameserver.handler.IItemHandler;
import com.l2jmega.gameserver.model.DressMe;
import com.l2jmega.gameserver.model.actor.Playable;
import com.l2jmega.gameserver.model.actor.instance.Player;
import com.l2jmega.gameserver.model.item.instance.ItemInstance;
import com.l2jmega.gameserver.network.serverpackets.MagicSkillUse;

public class Skins implements IItemHandler
{
    @Override
    public void useItem(Playable playable, ItemInstance item, boolean forceUse)
    {
        if (!(playable instanceof Player))
            return;

        final Player player = (Player) playable;

        if (player.isDressMeDisabled())
        {
            player.sendMessage("O sistema de skins está desativado para você.");
            return;
        }

        final DressMe newSkin = DressMeData.getInstance().getItemId(item.getItemId());
        if (newSkin == null)
            return;

        final DressMe currentSkin = player.getDress();

        if (currentSkin != null && isSameSkin(currentSkin, newSkin))
        {
            player.setDress(new DressMe()); // Reset default
            player.setDressMeEnabled(false);
            player.setDressMeHelmEnabled(false);

            player.broadcastPacket(new MagicSkillUse(player, player, 1036, 1, 4000, 0));
            player.broadcastUserInfo();
            player.sendMessage("Skin removida.");
            return;
        }

        player.setDress(newSkin);
        player.setDressMeEnabled(true);
        player.setDressMeHelmEnabled(newSkin.getHairId() > 0);

        player.broadcastPacket(new MagicSkillUse(player, player, 1036, 1, 4000, 0));
        player.broadcastUserInfo();
        player.sendMessage("Skin aplicada: " + item.getName());
    }

    private boolean isSameSkin(DressMe a, DressMe b)
    {
        return a.getChestId() == b.getChestId() &&
               a.getLegsId() == b.getLegsId() &&
               a.getGlovesId() == b.getGlovesId() &&
               a.getFeetId() == b.getFeetId() &&
               a.getHairId() == b.getHairId();
    }
}