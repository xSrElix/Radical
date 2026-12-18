package com.l2jmega.gameserver.handler.itemhandlers.hero;
 
import com.l2jmega.gameserver.handler.IItemHandler;
import com.l2jmega.gameserver.instancemanager.HeroManager;
import com.l2jmega.gameserver.model.actor.Playable;
import com.l2jmega.gameserver.model.actor.instance.Player;
import com.l2jmega.gameserver.model.item.instance.ItemInstance;
import com.l2jmega.gameserver.network.serverpackets.ExShowScreenMessage;
 
import java.sql.Date;
import java.text.SimpleDateFormat;
import java.util.logging.Logger;
 
public class Hero24h implements IItemHandler {
 
    protected static final Logger LOGGER = Logger.getLogger(Hero24h.class.getName());
    private static final long HERO_DURATION_MS = 24L * 60 * 60 * 1000; // 24 hours in milliseconds
 
    @Override
    public void useItem(Playable playable, ItemInstance item, boolean forceUse) {
        if (!(playable instanceof Player)) {
            return;
        }
 
        Player activeChar = (Player) playable;
 
        if (activeChar.isOlympiadProtection() || activeChar.isInCombat() || activeChar.isInOlympiadMode() || activeChar.isDead()) {
            activeChar.sendMessage("SYS: You cannot use this item right now.");
            return;
        }
 
        if (activeChar.isHero()) {
            activeChar.sendMessage("SYS: You already have Hero status.");
            return;
        }
 
        // Consume the item
        if (!playable.destroyItem("Consume", item.getObjectId(), 1, null, false)) {
            activeChar.sendMessage("SYS: Failed to consume the item.");
            return;
        }
 
        final long now = System.currentTimeMillis();
        long currentEnd = Math.max(now, HeroManager.getInstance().getHeroDuration(activeChar.getObjectId()));
        long newEndTime = currentEnd + HERO_DURATION_MS;
 
        if (HeroManager.getInstance().hasHeroPrivileges(activeChar.getObjectId())) {
            HeroManager.getInstance().updateHero(activeChar.getObjectId(), newEndTime);
        } else {
            HeroManager.getInstance().addHero(activeChar.getObjectId(), newEndTime);
        }
 
        // Message to the player
        String formatted = new SimpleDateFormat("dd MMM, HH:mm").format(new Date(newEndTime));
        String message = "Your Hero status will expire on " + formatted + ".";
        activeChar.sendPacket(new ExShowScreenMessage(message, 10000));
        activeChar.sendMessage("SYS: " + message);
    }
}