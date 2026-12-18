package com.l2jmega.gameserver.model.actor.instance;

import java.util.concurrent.ScheduledFuture;

import com.l2jmega.commons.concurrent.ThreadPool;
import com.l2jmega.gameserver.model.actor.Attackable;
import com.l2jmega.gameserver.model.actor.Creature;
import com.l2jmega.gameserver.model.actor.instance.Player;
import com.l2jmega.gameserver.model.actor.template.NpcTemplate;
import com.l2jmega.gameserver.network.serverpackets.ActionFailed;

public class NpcProtector extends Attackable
{
    private ScheduledFuture<?> _scanTask;

    public NpcProtector(int objectId, NpcTemplate template)
    {
        super(objectId, template);
    }

    @Override
    public void onSpawn()
    {
        super.onSpawn();

        stopScanTask();
        // Scanner ultra rápido
        _scanTask = ThreadPool.scheduleAtFixedRate(this::scanForPKs, 200, 200);
    }

    private void stopScanTask()
    {
        if (_scanTask != null)
        {
            _scanTask.cancel(false);
            _scanTask = null;
        }
    }

    @Override
    public void onDecay()
    {
        stopScanTask();
        super.onDecay();
    }

    @Override
    public void deleteMe()
    {
        stopScanTask();
        super.deleteMe();
    }

    private void scanForPKs()
    {
        if (isDead() || !isVisible())
            return;

        for (Player player : getKnownTypeInRadius(Player.class, 2000))
        {
            if (player == null || player.isDead())
                continue;

            if (player.getKarma() <= 0)
                continue;

            instaKill(player);
            return;
        }
    }

    private void instaKill(Player player)
    {
        // Mata no mesmo tick (sem IA, sem delay)
        player.reduceCurrentHp(
            player.getCurrentHp() + player.getCurrentCp() + 1,
            this,
            true,
            false,
            null
        );
    }

    @Override
    public boolean isAutoAttackable(Creature attacker)
    {
        return false;
    }

    @Override
    public void onAction(Player player)
    {
        player.sendPacket(ActionFailed.STATIC_PACKET);
    }
}
