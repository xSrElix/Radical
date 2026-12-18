package com.l2jmega.loginserver.network.clientpackets;

import java.security.GeneralSecurityException;
import java.sql.Connection;
import java.util.logging.Level;
import java.util.logging.Logger;

import javax.crypto.Cipher;

import com.l2jmega.Config;
import com.l2jmega.loginserver.GameServerTable;
import com.l2jmega.loginserver.GameServerTable.GameServerInfo;
import com.l2jmega.loginserver.L2LoginClient;
import com.l2jmega.loginserver.LoginController;
import com.l2jmega.loginserver.network.serverpackets.AccountKicked;
import com.l2jmega.loginserver.network.serverpackets.LoginFail;
import com.l2jmega.loginserver.network.serverpackets.LoginOk;
import com.l2jmega.loginserver.network.serverpackets.ServerList;
import com.l2jmega.L2DatabaseFactory;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

public class RequestAuthLogin extends L2LoginClientPacket
{
	private static Logger _log;
	private final byte[] _raw;
	private String _user;
	private String _password;
	private int _ncotp;

	public RequestAuthLogin()
	{
		_raw = new byte[128];
	}

	public String getPassword()
	{
		return _password;
	}

	public String getUser()
	{
		return _user;
	}

	public int getOneTimePassword()
	{
		return _ncotp;
	}

	@Override
	public boolean readImpl()
	{
		if (super._buf.remaining() >= 128)
		{
			this.readB(_raw);
			return true;
		}
		return false;
	}

	@Override
	public void run()
	{
	    _log.info("=================================================================");
	    _log.info("RequestAuthLogin.run() chamado! User: " + _user);
	    _log.info("=================================================================");

	    byte[] decrypted = null;
	    final L2LoginClient client = getClient();

	    try
	    {
	        final Cipher rsaCipher = Cipher.getInstance("RSA/ECB/nopadding");
	        rsaCipher.init(2, getClient().getRSAPrivateKey());
	        decrypted = rsaCipher.doFinal(_raw, 0, 128);
	        _log.info("Decryption bem-sucedida para user: " + _user);
	    }
	    catch (GeneralSecurityException e)
	    {
	        _log.warning("Erro na decryption para user: " + _user + " - " + e.toString());
	        e.printStackTrace();
	        return;
	    }

	    try
	    {
	        _user = new String(decrypted, 94, 14).trim().toLowerCase();
	        _password = new String(decrypted, 108, 16).trim();
	        _ncotp = decrypted[124];
	        _ncotp |= decrypted[125] << 8;
	        _ncotp |= decrypted[126] << 16;
	        _ncotp |= decrypted[127] << 24;
	        _log.info("User parsed: " + _user + " | Pass: [HIDDEN] | NCOTP: " + _ncotp);
	    }
	    catch (Exception e2)
	    {
	        _log.warning("Erro ao parse user/pass para user: " + _user + " - " + e2.toString());
	        e2.printStackTrace();
	        return;
	    }

	    final LoginController lc = LoginController.getInstance();

	    final LoginController.AuthLoginResult result = lc.tryAuthLogin(_user, _password, client);
	    _log.info("Auth result para user: " + _user + " = " + result);

	    switch (result)
	    {
	    	case AUTH_SUCCESS:
	    	{
	    	    client.setAccount(_user);
	    	    client.setState(L2LoginClient.LoginClientState.AUTHED_LOGIN);
	    	    client.setSessionKey(lc.assignSessionKeyToClient(_user, client));

	    	    _log.info("LOGIN AUTENTICADO COM SUCESSO → Conta: " + _user + " | Verificando Offline Farm...");

	    	    boolean hasOffline = false;
	    	    try (Connection con = L2DatabaseFactory.getInstance().getConnection();
	    	         PreparedStatement ps = con.prepareStatement("SELECT offline_mode, offline_char_name FROM accounts WHERE login = ?"))
	    	    {
	    	        ps.setString(1, _user);
	    	        try (ResultSet rs = ps.executeQuery())
	    	        {
	    	            if (rs.next() 
	    	                && rs.getInt("offline_mode") == 1 
	    	                && rs.getString("offline_char_name") != null 
	    	                && !rs.getString("offline_char_name").trim().isEmpty())
	    	            {
	    	                hasOffline = true;
	    	                _log.info("OFFLINE FARM VÁLIDO DETECTADO → Conta: " + _user + " | Char: " + rs.getString("offline_char_name"));
	    	            }
	    	            else
	    	            {
	    	                _log.info("Conta " + _user + " tem offline_mode inconsistente ou vazio → ignorando");
	    	            }
	    	        }
	    	    }
	    	    catch (Exception e)
	    	    {
	    	        _log.warning("Erro ao verificar offline_mode para " + _user + ": " + e);
	    	    }

	    	    if (hasOffline)
	    	    {
	    	        // 1. PRIMEIRO: Envia o kick para remover o player offline do world
	    	        for (GameServerInfo gsi : GameServerTable.getInstance().getRegisteredGameServers().values())
	    	        {
	    	            if (gsi.isAuthed() && gsi.getGameServerThread() != null)
	    	            {
	    	                gsi.getGameServerThread().kickPlayer(_user.toLowerCase());
	    	                _log.info("KickPlayer enviado para GS ID: " + gsi.getId() + " → conta: " + _user);
	    	            }
	    	        }

	    	        // Pequena pausa opcional para garantir que o kick seja processado (não obrigatório, mas ajuda em casos raros)
	    	        try {
	    	            Thread.sleep(500); // 0.5 segundo — seguro e não trava nada
	    	        } catch (InterruptedException e) {
	    	            Thread.currentThread().interrupt();
	    	        }

	    	        // 2. DEPOIS: Limpa o banco (agora com segurança que o player já foi removido)
	    	        try (Connection con = L2DatabaseFactory.getInstance().getConnection();
	    	             PreparedStatement ps = con.prepareStatement("UPDATE accounts SET offline_mode = 0, offline_char_name = NULL WHERE login = ?"))
	    	        {
	    	            ps.setString(1, _user);
	    	            ps.executeUpdate();
	    	            _log.info("Banco limpo: offline_mode = 0 para conta: " + _user);
	    	        }
	    	        catch (Exception e)
	    	        {
	    	            _log.warning("Erro ao limpar offline_mode para " + _user + ": " + e);
	    	        }

	    	        // Desconecta o cliente na tela de login
	    	        client.close(LoginFail.LoginFailReason.REASON_ACCOUNT_IN_USE);
	    	        _log.info("Cliente desconectado na tela de login (Account in use) → " + _user);
	    	        return;
	    	    }

	    	    // Sem Offline Farm → login normal
	    	    _log.info("Nenhum Offline Farm → Prosseguindo com login normal para: " + _user);
	    	    if (Config.SHOW_LICENCE)
	    	        client.sendPacket(new LoginOk(client.getSessionKey()));
	    	    else
	    	        client.sendPacket(new ServerList(client));

	    	    break;
	    	}
	        case INVALID_PASSWORD:
	        {
	            client.close(LoginFail.LoginFailReason.REASON_USER_OR_PASS_WRONG);
	            break;
	        }
	        case ACCOUNT_BANNED:
	        {
	            client.close(new AccountKicked(AccountKicked.AccountKickedReason.REASON_PERMANENTLY_BANNED));
	            break;
	        }
	        case ALREADY_ON_LS:
	        {
	            final L2LoginClient oldClient;
	            if ((oldClient = lc.getAuthedClient(_user)) != null)
	            {
	                lc.removeAuthedLoginClient(_user);
	                oldClient.close(LoginFail.LoginFailReason.REASON_ACCOUNT_IN_USE);
	            }
	            client.close(LoginFail.LoginFailReason.REASON_ACCOUNT_IN_USE);
	            break;
	        }
	        case ALREADY_ON_GS:
	        {
	            final GameServerTable.GameServerInfo gsi;
	            if ((gsi = lc.getAccountOnGameServer(_user)) != null)
	            {
	                client.close(LoginFail.LoginFailReason.REASON_ACCOUNT_IN_USE);
	                if (gsi.isAuthed())
	                    gsi.getGameServerThread().kickPlayer(_user);
	            }
	            break;
	        }
	    }
	}

	static
	{
		RequestAuthLogin._log = Logger.getLogger(RequestAuthLogin.class.getName());
	}
}
