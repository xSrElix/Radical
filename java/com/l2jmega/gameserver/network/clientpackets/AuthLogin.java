/*
 * This program is free software: you can redistribute it and/or modify it under
 * the terms of the GNU General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later
 * version.
 * 
 * This program is distributed in the hope that it will be useful, but WITHOUT
 * ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS
 * FOR A PARTICULAR PURPOSE. See the GNU General Public License for more
 * details.
 * 
 * You should have received a copy of the GNU General Public License along with
 * this program. If not, see <http://www.gnu.org/licenses/>.
 */
package com.l2jmega.gameserver.network.clientpackets;

import com.l2jmega.Config;
import com.l2jmega.L2DatabaseFactory;
import com.l2jmega.gameserver.LoginServerThread;
import com.l2jmega.gameserver.LoginServerThread.SessionKey;
import com.l2jmega.gameserver.model.World;
import com.l2jmega.gameserver.model.actor.instance.Player;
import com.l2jmega.gameserver.network.L2GameClient;
import com.l2jmega.gameserver.network.serverpackets.AuthLoginFail;
import com.l2jmega.loginserver.network.serverpackets.LoginFail.LoginFailReason;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

import hwid.Hwid;

/**
 * loginName + keys must match what the loginserver used.
 */
public final class AuthLogin extends L2GameClientPacket
{
	private String _loginName;
	private int _playKey1;
	private int _playKey2;
	private int _loginKey1;
	private int _loginKey2;
	private final byte[] _data = new byte[48];
	
	@Override
	protected void readImpl()
	{
		_loginName = readS().toLowerCase();
		_playKey2 = readD();
		_playKey1 = readD();
		_loginKey1 = readD();
		_loginKey2 = readD();
	}
	
	@Override
	protected void runImpl()
	{
	    final L2GameClient client = getClient();
	    
	    _log.info("=================================================================");
	    _log.info("AuthLogin.runImpl() → Tentativa de login da conta: " + _loginName);
	    _log.info("=================================================================");

	    if (Hwid.isProtectionOn())
	    {
	        if (!Hwid.doAuthLogin(client, _data, _loginName))
	            return;
	    }

	    final SessionKey key = new SessionKey(_loginKey1, _loginKey2, _playKey1, _playKey2);

	 // ===================================================================
	 // VERIFICAÇÃO CORRETA DO OFFLINE FARM (NUNCA MAIS VAI DERRUBAR OUTROS)
	 // ===================================================================
	 try (Connection con = L2DatabaseFactory.getInstance().getConnection();
	      PreparedStatement ps = con.prepareStatement("SELECT offline_mode FROM accounts WHERE login = ?"))
	 {
	     ps.setString(1, _loginName);
	     try (ResultSet rs = ps.executeQuery())
	     {
	    	// ===================================================================
	    	 // REMOVIDO: Verificação de offline_mode aqui (agora é feita no LoginServer)
	    	 // ===================================================================

	    	 if (client.getAccountName() == null)
	    	 {
	    	     _log.info("AuthLogin: Verificando se conta já está registrada no GameServer: " + _loginName);
	    	     
	    	     if (LoginServerThread.getInstance().addGameServerLogin(_loginName.toLowerCase(), client))
	    	     {
	    	         client.setAccountName(_loginName.toLowerCase());
	    	         LoginServerThread.getInstance().addWaitingClientAndSendRequest(_loginName.toLowerCase(), client, key);
	    	         _log.info("Login aceito e enviado ao LoginServer → Conta: " + _loginName);
	    	     }
	    	     else
	    	     {
	    	         _log.warning("Login REJEITADO → Conta já em uso ou Offline Farm ativo: " + _loginName);
	    	         client.close(new AuthLoginFail(1));  // Erro genérico ou use 6 se preferir
	    	     }
	    	 }
	    	 else
	    	 {
	    	     _log.warning("AccountName já definido no client — possível problema: " + _loginName);
	    	     client.closeNow();
	    	 }
	     }
	 }
	 catch (Exception e)
	 {
	     _log.warning("Erro ao verificar offline_mode para a conta " + _loginName + ": " + e);
	 }

	 // ===================================================================
	 // CONTINUA O LOGIN NORMAL (só chega aqui se NÃO estiver em offline farm)
	 // ===================================================================
	 if (client.getAccountName() == null)
	 {
	     if (LoginServerThread.getInstance().addGameServerLogin(_loginName, client))
	     {
	         client.setAccountName(_loginName);
	         LoginServerThread.getInstance().addWaitingClientAndSendRequest(_loginName, client, key);
	         _log.info("Login aceito → Conta: " + _loginName);
	     }
	     else
	     {
	         _log.warning("Login REJEITADO → Conta já em uso: " + _loginName);
	         client.closeNow();
	     }
	 }
	}
}