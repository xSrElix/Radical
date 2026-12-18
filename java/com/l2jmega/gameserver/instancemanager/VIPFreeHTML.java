package com.l2jmega.gameserver.instancemanager;

import com.l2jmega.gameserver.handler.admincommandhandlers.AdminCustom;
import com.l2jmega.gameserver.model.actor.instance.Player;

public class VIPFreeHTML implements Runnable {
    private Player _activeChar;

    public VIPFreeHTML(Player activeChar) {
        _activeChar = activeChar;
    }

    @Override
    public void run() {
        if (_activeChar.isOnline() && !VipManager.getInstance().hasUsedFreeVip(_activeChar.getObjectId())) {
            AdminCustom.showHtml(_activeChar);
        } else if (_activeChar.isOnline()) {
            _activeChar.sendMessage("Você já usou seu VIP Free e não pode obtê-lo novamente.");
        }
    }
}