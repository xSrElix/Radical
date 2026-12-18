package com.l2jmega.gameserver.handler.itemhandlers.custom;

import com.l2jmega.gameserver.handler.IItemHandler;
import com.l2jmega.gameserver.model.L2Skill;
import com.l2jmega.gameserver.model.actor.Playable;
import com.l2jmega.gameserver.model.actor.ai.CtrlIntention;
import com.l2jmega.gameserver.model.actor.instance.Pet;
import com.l2jmega.gameserver.model.actor.instance.Player;
import com.l2jmega.gameserver.model.actor.instance.Servitor;
import com.l2jmega.gameserver.model.holder.IntIntHolder;
import com.l2jmega.gameserver.model.item.instance.ItemInstance;
import com.l2jmega.gameserver.network.SystemMessageId;
import com.l2jmega.gameserver.network.serverpackets.ExUseSharedGroupItem;

public class InfiniteBuffItems implements IItemHandler {
    @Override
    public void useItem(Playable playable, ItemInstance item, boolean forceUse) {
        if (playable instanceof Servitor) return;

        final boolean isPet = playable instanceof Pet;
        final Player activeChar = playable.getActingPlayer();

        // Pets checks, se quiser manter.
        if (isPet && !item.isTradable()) {
            activeChar.sendPacket(SystemMessageId.ITEM_NOT_FOR_PETS);
            return;
        }

        final IntIntHolder[] skills = item.getEtcItem().getSkills();
        if (skills == null) return;

        for (IntIntHolder skillInfo : skills) {
            if (skillInfo == null) continue;

            final L2Skill itemSkill = skillInfo.getSkill();
            if (itemSkill == null) continue;

            if (!itemSkill.checkCondition(playable, playable.getTarget(), false)) return;

            if (playable.isSkillDisabled(itemSkill)) return;

            if (!itemSkill.isPotion() && playable.isCastingNow()) return;

            // Aqui removemos o destroyItem pra uso infinito.
            // Mas mantenha o cast da skill.
            if (itemSkill.isPotion() || itemSkill.isSimultaneousCast()) {
                playable.doSimultaneousCast(itemSkill);
                // Suporte a summons se quiser.
                if (!isPet && activeChar.hasServitor()) {
                    activeChar.getPet().doSimultaneousCast(itemSkill);
                }
            } else {
                playable.getAI().setIntention(CtrlIntention.IDLE);
                if (!playable.useMagic(itemSkill, forceUse, false)) return;
            }

            // Mensagens e buffs icons, copie o que precisar da original.

            // Reuse delay, pra cooldown sem consumo.
            int reuseDelay = itemSkill.getReuseDelay();
            if (item.isEtcItem()) {
                if (item.getEtcItem().getReuseDelay() > reuseDelay) reuseDelay = item.getEtcItem().getReuseDelay();
                playable.addTimeStamp(itemSkill, reuseDelay);
                if (reuseDelay != 0) playable.disableSkill(itemSkill, reuseDelay);

                if (!isPet) {
                    final int group = item.getEtcItem().getSharedReuseGroup();
                    if (group >= 0) activeChar.sendPacket(new ExUseSharedGroupItem(item.getItemId(), group, reuseDelay, reuseDelay));
                }
            } else if (reuseDelay > 0) {
                playable.addTimeStamp(itemSkill, reuseDelay);
                playable.disableSkill(itemSkill, reuseDelay);
            }
        }
    }
}