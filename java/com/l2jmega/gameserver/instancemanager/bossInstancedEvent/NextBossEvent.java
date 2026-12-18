package com.l2jmega.gameserver.instancemanager.bossInstancedEvent;

import com.l2jmega.Config;
import com.l2jmega.commons.concurrent.ThreadPool;
import com.l2jmega.gameserver.model.World;
import com.l2jmega.gameserver.model.actor.instance.Player;
import com.l2jmega.gameserver.network.clientpackets.Say2;
import com.l2jmega.gameserver.network.serverpackets.CreatureSay;

import java.util.Calendar;

public class NextBossEvent
{
    private static NextBossEvent _instance;
    public static NextBossEvent getInstance() { return _instance == null ? _instance = new NextBossEvent() : _instance; }

    private NextBossEvent() {}

    public void startCalculationOfNextEventTime()
    {
        long nextTime = getNextEventTime();
        long delay = nextTime - System.currentTimeMillis();

        // APENAS abre o registro no horário exato
        ThreadPool.schedule(() ->
        {
            announce("Boss Event: Registration is now OPEN!");
            announce("Registration NPC in Giran, or use .bossevent to join!");
            announce("Event duration: 10 minutes!");

            // Inicia o evento e a contagem OFICIAL (a única!)
            BossEvent.getInstance().startRegistration();

            // Reagenda o próximo evento
            startCalculationOfNextEventTime();

        }, Math.max(5000, delay));
    }

    private void scheduleAnnounce(long baseDelay, long offsetFromStart, String message)
    {
        long when = baseDelay + offsetFromStart;
        if (when > System.currentTimeMillis() + 5000)
            ThreadPool.schedule(() -> announce("§e" + message), when - System.currentTimeMillis());
    }

    public static void announce(String text)
    {
        CreatureSay cs = new CreatureSay(0, Say2.ANNOUNCEMENT, "", text);
        for (Player p : World.getInstance().getPlayers())
        {
            if (p != null && p.isOnline())
                p.sendPacket(cs);
        }
    }

    private long getNextEventTime()
    {
        Calendar now = Calendar.getInstance();
        Calendar next = null;

        for (String time : Config.BOSS_EVENT_TIME_OF_DAY)
        {
            String[] p = time.split(":");
            int h = Integer.parseInt(p[0].trim());
            int m = p.length > 1 ? Integer.parseInt(p[1].trim()) : 0;

            Calendar cal = (Calendar) now.clone();
            cal.set(Calendar.HOUR_OF_DAY, h);
            cal.set(Calendar.MINUTE, m);
            cal.set(Calendar.SECOND, 0);
            cal.set(Calendar.MILLISECOND, 0);

            if (cal.getTimeInMillis() <= System.currentTimeMillis())
                cal.add(Calendar.DAY_OF_MONTH, 1);

            if (next == null || cal.before(next))
                next = cal;
        }

        return next != null ? next.getTimeInMillis() : System.currentTimeMillis() + 4*3600000L;
    }

    public static String getTimeRemaining()
    {
        long diff = getInstance().getNextEventTime() - System.currentTimeMillis();
        if (diff <= 0) return "Now!";

        long h = diff / 3600000L;
        long m = (diff / 60000L) % 60;
        long s = (diff / 1000L) % 60;

        if (h > 0) return h + "h " + m + "min";
        if (m > 0) return m + "min " + s + "s";
        return s + " seconds";
    }
}