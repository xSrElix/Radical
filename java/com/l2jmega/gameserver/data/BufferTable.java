package com.l2jmega.gameserver.data;

import java.io.File;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;

import com.l2jmega.commons.lang.StringUtil;

import com.l2jmega.Config;
import com.l2jmega.L2DatabaseFactory;
import com.l2jmega.gameserver.model.World;
import com.l2jmega.gameserver.model.actor.instance.Player;
import com.l2jmega.gameserver.model.holder.BuffSkillHolder;
import com.l2jmega.gameserver.xmlfactory.XMLDocumentFactory;

import org.w3c.dom.Document;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;

/**
 * This class loads available skills and stores players' buff schemes into _schemesTable.
 */
public class BufferTable
{
	private static final Logger _log = Logger.getLogger(BufferTable.class.getName());
	
	private static final String LOAD_SCHEMES = "SELECT * FROM buffer_schemes";
	private static final String DELETE_SCHEMES = "TRUNCATE TABLE buffer_schemes";
	private static final String INSERT_SCHEME = "INSERT INTO buffer_schemes (object_id, scheme_name, skills) VALUES (?,?,?)";
	
	private final Map<Integer, HashMap<String, ArrayList<Integer>>> _schemesTable = new ConcurrentHashMap<>();
	private final Map<Integer, BuffSkillHolder> _availableBuffs = new LinkedHashMap<>();
	
	public BufferTable()
	{
		int count = 0;
		
		try (Connection con = L2DatabaseFactory.getInstance().getConnection())
		{
			PreparedStatement st = con.prepareStatement(LOAD_SCHEMES);
			ResultSet rs = st.executeQuery();
			
			while (rs.next())
			{
				final int objectId = rs.getInt("object_id");
				
				final String schemeName = rs.getString("scheme_name");
				final String[] skills = rs.getString("skills").split(",");
				
				ArrayList<Integer> schemeList = new ArrayList<>();
				
				for (String skill : skills)
				{
					// Don't feed the skills list if the list is empty.
					if (skill.isEmpty())
						break;
					
					schemeList.add(Integer.valueOf(skill));
				}
				
				setScheme(objectId, schemeName, schemeList);
				count++;
			}
			
			rs.close();
			st.close();
		}
		catch (Exception e)
		{
			_log.warning("BufferTable: Failed to load buff schemes : " + e);
		}
		
		try
		{
			final File f = new File("./data/xml/buffer_skills.xml");
			final Document doc = XMLDocumentFactory.getInstance().loadDocument(f);
			final Node n = doc.getFirstChild();
			
			for (Node d = n.getFirstChild(); d != null; d = d.getNextSibling())
			{
				if (!d.getNodeName().equalsIgnoreCase("category"))
					continue;
				
				final String category = d.getAttributes().getNamedItem("type").getNodeValue();
				
				for (Node c = d.getFirstChild(); c != null; c = c.getNextSibling())
				{
					if (!c.getNodeName().equalsIgnoreCase("buff"))
						continue;
					
					final NamedNodeMap attrs = c.getAttributes();
					final int skillId = Integer.parseInt(attrs.getNamedItem("id").getNodeValue());
					
					_availableBuffs.put(skillId, new BuffSkillHolder(skillId, Integer.parseInt(attrs.getNamedItem("price").getNodeValue()), category, attrs.getNamedItem("desc").getNodeValue()));
				}
			}
		}
		catch (Exception e)
		{
			_log.warning("BufferTable: Failed to load buff info : " + e);
		}
		_log.info("BufferTable: Loaded " + count + " players schemes and " + _availableBuffs.size() + " available buffs.");
	}
	
	public void saveSchemes()
	{
	    try (Connection con = L2DatabaseFactory.getInstance().getConnection();
	         PreparedStatement deleteStmt = con.prepareStatement(DELETE_SCHEMES);
	         PreparedStatement insertStmt = con.prepareStatement(INSERT_SCHEME))
	    {
	        // Apaga todos os schemes antigos
	        deleteStmt.executeUpdate();

	        int savedSchemes = 0;
	        int invalidSchemes = 0;

	        // Percorre todos os players e schemes
	        for (Map.Entry<Integer, HashMap<String, ArrayList<Integer>>> playerEntry : _schemesTable.entrySet())
	        {
	            int playerId = playerEntry.getKey();
	            Player player = World.getInstance().getPlayer(playerId); // Pode ser null se offline

	            for (Map.Entry<String, ArrayList<Integer>> schemeEntry : playerEntry.getValue().entrySet())
	            {
	                String schemeName = schemeEntry.getKey();
	                ArrayList<Integer> skills = schemeEntry.getValue();

	                // === VALIDAÇÃO: Máximo 65 buffs por scheme ===
	                if (skills.size() > 65)
	                {
	                    invalidSchemes++;
	                    _log.warning("BufferTable: Scheme \"" + schemeName + "\" do player ID " + playerId + " tem " + skills.size() + " buffs (máx 65). Removido ao salvar.");

	                    if (player != null)
	                    {
	                        player.sendMessage("Seu scheme \"" + schemeName + "\" excedeu o limite de 65 buffs e foi removido.");
	                    }

	                    // Remove o scheme inválido da memória (não será salvo)
	                    playerEntry.getValue().remove(schemeName);
	                    continue; // pula para o próximo scheme
	                }

	                // Constrói a string de skills: 1001,1002,1035,...
	                StringBuilder sb = new StringBuilder();
	                for (int skillId : skills)
	                {
	                    StringUtil.append(sb, skillId, ",");
	                }

	                if (sb.length() > 0)
	                    sb.setLength(sb.length() - 1); // remove última vírgula

	                insertStmt.setInt(1, playerId);
	                insertStmt.setString(2, schemeName);
	                insertStmt.setString(3, sb.toString());
	                insertStmt.addBatch();

	                savedSchemes++;
	            }
	        }

	        // Executa todos os INSERTs de uma vez
	        insertStmt.executeBatch();

	        _log.info("BufferTable: Salvou " + savedSchemes + " schemes válidos. " + invalidSchemes + " schemes inválidos foram removidos (mais de 65 buffs).");
	    }
	    catch (Exception e)
	    {
	        _log.warning("BufferTable: Erro crítico ao salvar schemes: " + e);
	    }
	}
	
	public void setScheme(int playerId, String schemeName, ArrayList<Integer> list)
	{
	    // Verifica se a lista tem mais de 65 buffs
	    if (list.size() > 65)
	    {
	        // Encontra o player online para enviar mensagem (se estiver logado)
	        Player player = World.getInstance().getPlayer(playerId);
	        if (player != null)
	        {
	            player.sendMessage("Erro: Você não pode salvar mais de 65 buffs em um scheme.");
	            player.sendMessage("O scheme \"" + schemeName + "\" foi rejeitado.");
	        }
	        
	        _log.warning("BufferTable: Player " + playerId + " tentou salvar scheme \"" + schemeName + "\" com " + list.size() + " buffs (máximo permitido: 65).");
	        return;
	    }

	    if (!_schemesTable.containsKey(playerId))
	        _schemesTable.put(playerId, new HashMap<>());
	    else if (_schemesTable.get(playerId).size() >= Config.BUFFER_MAX_SCHEMES)
	    {
	        // Mensagem caso exceda o número máximo de schemes por player
	        Player player = World.getInstance().getPlayer(playerId);
	        if (player != null)
	            player.sendMessage("Você já possui o máximo de " + Config.BUFFER_MAX_SCHEMES + " schemes salvos.");
	        return;
	    }

	    _schemesTable.get(playerId).put(schemeName, list);
	}
	
	/**
	 * @param playerId : The player objectId to check.
	 * @return the list of schemes for a given player.
	 */
	public Map<String, ArrayList<Integer>> getPlayerSchemes(int playerId)
	{
		return _schemesTable.get(playerId);
	}
	
	/**
	 * @param playerId : The player objectId to check.
	 * @param schemeName : The scheme name to check.
	 * @return the List holding skills for the given scheme name and player, or null (if scheme or player isn't registered).
	 */
	public List<Integer> getScheme(int playerId, String schemeName)
	{
		if (_schemesTable.get(playerId) == null || _schemesTable.get(playerId).get(schemeName) == null)
			return Collections.emptyList();
		
		return _schemesTable.get(playerId).get(schemeName);
	}
	
	/**
	 * @param playerId : The player objectId to check.
	 * @param schemeName : The scheme name to check.
	 * @param skillId : The skill id to check.
	 * @return true if the skill is already registered on the scheme, or false otherwise.
	 */
	public boolean getSchemeContainsSkill(int playerId, String schemeName, int skillId)
	{
		final List<Integer> skills = getScheme(playerId, schemeName);
		if (skills.isEmpty())
			return false;
		
		for (int id : skills)
		{
			if (id == skillId)
				return true;
		}
		return false;
	}
	
	/**
	 * @param groupType : The type of skills to return.
	 * @return a list of skills ids based on the given groupType.
	 */
	public List<Integer> getSkillsIdsByType(String groupType)
	{
		List<Integer> skills = new ArrayList<>();
		for (BuffSkillHolder skill : _availableBuffs.values())
		{
			if (skill.getType().equalsIgnoreCase(groupType))
				skills.add(skill.getId());
		}
		return skills;
	}
	
	/**
	 * @return a list of all buff types available.
	 */
	public List<String> getSkillTypes()
	{
		List<String> skillTypes = new ArrayList<>();
		for (BuffSkillHolder skill : _availableBuffs.values())
		{
			if (!skillTypes.contains(skill.getType()))
				skillTypes.add(skill.getType());
		}
		return skillTypes;
	}
	
	public BuffSkillHolder getAvailableBuff(int skillId)
	{
		return _availableBuffs.get(skillId);
	}
	
	public static BufferTable getInstance()
	{
		return SingletonHolder.INSTANCE;
	}
	
	private static class SingletonHolder
	{
		protected static final BufferTable INSTANCE = new BufferTable();
	}
}