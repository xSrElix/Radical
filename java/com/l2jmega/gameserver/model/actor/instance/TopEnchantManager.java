package com.l2jmega.gameserver.model.actor.instance;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.*;

import com.l2jmega.L2DatabaseFactory;
import com.l2jmega.gameserver.data.ItemTable;
import com.l2jmega.gameserver.model.item.kind.Armor;
import com.l2jmega.gameserver.model.item.kind.Item;
import com.l2jmega.gameserver.model.item.kind.Weapon;
import com.l2jmega.gameserver.model.actor.template.NpcTemplate;
import com.l2jmega.gameserver.network.serverpackets.NpcHtmlMessage;

public class TopEnchantManager extends Folk
{
    private static final int MAX_RANKING = 15; // APENAS 10 PRIMEIROS
    private static final int MAX_ENCHANT = 1000;

    public TopEnchantManager(int objectId, NpcTemplate template)
    {
        super(objectId, template);
    }

    @Override
    public void onBypassFeedback(Player player, String command)
    {
        if (command.isEmpty()) return;

        if (command.equalsIgnoreCase("topweapons"))
            showTop(player, "weapon", "Armas");
        else if (command.equalsIgnoreCase("toparmors"))
            showTop(player, "armor", "Armaduras");
        else if (command.equalsIgnoreCase("topjewels"))
            showTop(player, "jewel", "Joias");
    }

    private void showTop(Player player, String type, String title)
    {
        List<TopEntry> entries = getTopEntries(type);
        NpcHtmlMessage html = new NpcHtmlMessage(getObjectId());
        StringBuilder sb = new StringBuilder(1500);

        sb.append("<html><title>Top ").append(title).append("</title><body>");
        sb.append("<center><font color=\"LEVEL\">Top 10 ").append(title).append("</font></center><br>");

        sb.append("<table width=280 bgcolor=111111 cellspacing=1 cellpadding=3>");

        if (entries.isEmpty())
        {
            sb.append("<tr><td colspan=4 align=center><font color=LEVEL>Nenhum item encontrado.</font></td></tr>");
        }
        else
        {
            // CABEÇALHO
            sb.append("<tr>")
              .append("<td width=25 align=center><font color=FFFF00>#</font></td>")
              .append("<td width=80><font color=FFFF00>Jogador</font></td>")
              .append("<td width=60 align=center><font color=FFFF00>Enchant</font></td>")
              .append("<td width=115><font color=FFFF00>Item</font></td>")
              .append("</tr>");

            // ITENS (máx 10)
            for (int i = 0; i < entries.size(); i++)
            {
                TopEntry e = entries.get(i);
                String shortName = e.itemName.length() > 20 ? e.itemName.substring(0, 17) + "..." : e.itemName;

                sb.append("<tr>")
                  .append("<td align=center>").append(i + 1).append("</td>")
                  .append("<td>").append(e.name).append("</td>")
                  .append("<td align=center><font color=00FF00>").append(e.enchant).append("</font></td>")
                  .append("<td style=\"white-space:nowrap; overflow:hidden; text-overflow:ellipsis;\" title=\"").append(e.itemName).append("\">").append(shortName).append("</td>")
                  .append("</tr>");
            }
        }

        sb.append("</table>");
        sb.append("</body></html>");

        html.setHtml(sb.toString());
        player.sendPacket(html);
    }

    private List<TopEntry> getTopEntries(String type)
    {
        List<TopEntry> candidates = new ArrayList<>();

        int limit = 500; // Pega MUITO pra cobrir todos os servidores

        String sql = """
            SELECT C.char_name, I.enchant_level, I.item_id
            FROM characters C
            INNER JOIN items I ON C.obj_Id = I.owner_id
            WHERE C.accesslevel = 0
              AND I.enchant_level > 0
              AND I.enchant_level <= ?
            ORDER BY I.enchant_level DESC, C.char_name ASC
            LIMIT ?
            """;

        try (Connection con = L2DatabaseFactory.getInstance().getConnection();
             PreparedStatement ps = con.prepareStatement(sql))
        {
            ps.setInt(1, MAX_ENCHANT);
            ps.setInt(2, limit);

            try (ResultSet rs = ps.executeQuery())
            {
                Map<Integer, String> nameCache = new HashMap<>();
                while (rs.next())
                {
                    int itemId = rs.getInt("item_id");
                    Item item = ItemTable.getInstance().getTemplate(itemId);
                    if (item == null) continue;

                    // FILTRO PERFEITO POR CATEGORIA
                    boolean match = switch (type) {
                        case "weapon" -> item instanceof Weapon;
                        case "armor"  -> item instanceof Armor && !isJewel(item);
                        case "jewel"  -> item instanceof Armor && isJewel(item);
                        default -> false;
                    };

                    if (!match) continue;

                    String itemName = nameCache.computeIfAbsent(itemId, id -> item.getName());

                    candidates.add(new TopEntry(
                        rs.getString("char_name"),
                        rs.getInt("enchant_level"),
                        itemName
                    ));
                }
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        // Ordena por enchant DESC e pega top 10
        candidates.sort((a, b) -> Integer.compare(b.enchant, a.enchant));
        return candidates.size() > MAX_RANKING ? candidates.subList(0, MAX_RANKING) : candidates;
    }

    // ✅ 100% CORRETO PARA TODAS AS JOIAS (incluindo boss do XML)
    private boolean isJewel(Item item)
    {
        int bodyPart = item.getBodyPart();
        return (bodyPart & Item.SLOT_NECK) != 0          // Necklace of Valakas, Frintezza's Necklace
            || (bodyPart & Item.SLOT_R_EAR) != 0         // Earring of Antharas, Zaken's Earring
            || (bodyPart & Item.SLOT_L_EAR) != 0         // Earring of Orfen
            || (bodyPart & Item.SLOT_R_FINGER) != 0      // Ring of Baium, Ring of Queen Ant
            || (bodyPart & Item.SLOT_L_FINGER) != 0;     // Ring of Core
    }

    private static class TopEntry
    {
        final String name, itemName;
        final int enchant;
        TopEntry(String name, int enchant, String itemName)
        {
            this.name = name;
            this.enchant = enchant;
            this.itemName = itemName;
        }
    }

    @Override
    public String getHtmlPath(int npcId, int val)
    {
        return "data/html/topmanager/" + (val == 0 ? npcId : npcId + "-" + val) + ".htm";
    }
}