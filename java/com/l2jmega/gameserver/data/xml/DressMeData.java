package com.l2jmega.gameserver.data.xml;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import com.l2jmega.commons.data.xml.XMLDocument;
import com.l2jmega.gameserver.model.DressMe;

import org.w3c.dom.Document;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

public class DressMeData extends XMLDocument
{
    private static final Log LOGGER = LogFactory.getLog(DressMeData.class);

    private final List<DressMe> _entries = new ArrayList<>();

    protected DressMeData()
    {
        load();
    }

    public void reload()
    {
        _entries.clear();
        load();
    }

    @Override
    protected void load()
    {
        loadDocument("./data/xml/dressMe.xml");
        LOGGER.info("Loaded {} dressme templates.");
    }

    @Override
    protected void parseDocument(Document doc, File f)
    {
        forEach(doc, "list", listNode -> forEach(listNode, "dressme", dressNode -> _entries.add(new DressMe(parseAttributes(dressNode)))));
    }

    public DressMe getItemId(int itemId)
    {
        return _entries.stream().filter(x -> x.getItemId() == itemId).findFirst().orElse(null);
    }

    public List<DressMe> getEntries()
    {
        return _entries;
    }

    public static DressMeData getInstance()
    {
        return SingletonHolder.INSTANCE;
    }

    private static class SingletonHolder
    {
        protected static final DressMeData INSTANCE = new DressMeData();
    }
    
    public void reloadPL() 
    { _entries.clear(); Playerload(); 
    } 
    
    public void Playerload() 
    { loadDocument("./data/xml/dressMe.xml"); 
    }
}