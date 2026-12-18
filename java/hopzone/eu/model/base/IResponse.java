/*
 * Copyright (c) 2024 DenArt Designs
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */
package hopzone.eu.model.base;

import java.io.BufferedReader;
import java.io.DataOutputStream;
import java.io.FileNotFoundException;
import java.io.InputStreamReader;
import java.io.IOException;  // ← IMPORT NOVO PARA IOException
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.stream.Collectors;

import hopzone.eu.Configurations;
import hopzone.eu.gui.Gui;
import hopzone.eu.util.Json;
import hopzone.eu.util.Logs;
import hopzone.eu.vote.VDSystem;

/**
 * @Author Nightwolf iToPz Discord: https://discord.gg/KkPms6B5aE
 * @Author Rationale Base structure credits goes on Rationale Discord: Rationale#7773
 * <p>
 * VDS Stands for: Vote Donation System Script website: https://itopz.com/ Partner website: https://hopzone.eu/ Script version: 1.8 Pack Support: aCis 401
 * <p>
 * Freemium Donate Panel V4: https://www.denart-designs.com/ Download: https://mega.nz/folder/6oxUyaIJ#qQDUXeoXlPvBjbPMDYzu-g Buy: https://shop.denart-designs.com/product/auto-donate-panel-v4/ Quick Guide: https://github.com/nightw0lv/VDSystem/tree/master/Guide
 */
public abstract class IResponse
{
	protected static final Logs _log = new Logs(IResponse.class.getSimpleName());
	
	private final String _url;
	
	public IResponse(final String url)
	{
		_url = url;
	}
	
	public abstract void onFetch(final String TOPSITE, final int responseCode, final Json response);
	
	public abstract String replaceURL(final String retailURL);
	
	/**
	 * Returns the URL of the connection
	 * @return String
	 */
	public String getUrl()
	{
		return _url;
	}
	
	/**
	 * Connection to hopzone
	 * @param TOPSITE
	 * @param TYPE
	 * @return IResponse object
	 */
	public IResponse connect(final String TOPSITE, final VDSystem.VoteType TYPE)
	{
	    int responseCode = -1;
	    HttpURLConnection connection = null;

	    try
	    {
	        final URL url = new URL(replaceURL(_url));
	        connection = (HttpURLConnection) url.openConnection();
	        connection.addRequestProperty("User-Agent", "Mozilla/5.0");
	        connection.setConnectTimeout(5000);
	        connection.setReadTimeout(5000);
	        connection.setDoOutput(true);

	        // POST para L2NETWORK e TOP4TEAMBR (mantido)
	        if (TOPSITE.equals("L2NETWORK"))
	        {
	            String urlParameters = "apiKey=" + Configurations.L2NETWORK_API_KEY + "&type=1&player=";
	            byte[] postData = urlParameters.getBytes(StandardCharsets.UTF_8);
	            connection.setRequestMethod("POST");
	            connection.setRequestProperty("Content-Length", Integer.toString(postData.length));
	            try (DataOutputStream wr = new DataOutputStream(connection.getOutputStream()))
	            {
	                wr.write(postData);
	                responseCode = 200;
	            }
	        }
	        else if (TOPSITE.equals("TOP4TEAMBR"))
	        {
	            String urlParameters = "apiKey=" + Configurations.TOP4TEAMBR_API_KEY;
	            byte[] postData = urlParameters.getBytes(StandardCharsets.UTF_8);
	            connection.setRequestMethod("POST");
	            connection.setRequestProperty("Content-Length", Integer.toString(postData.length));
	            try (DataOutputStream wr = new DataOutputStream(connection.getOutputStream()))
	            {
	                wr.write(postData);
	                responseCode = 200;
	            }
	        }
	        else
	        {
	            responseCode = connection.getResponseCode();
	        }

	        if (responseCode == 200)
	        {
	            try (BufferedReader reader = new BufferedReader(new InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8)))
	            {
	                String content = reader.lines().collect(Collectors.joining());
	                onFetch(TOPSITE, responseCode, new Json(content, TOPSITE, TYPE));
	            }
	        }
	        else
	        {
	            _log.info(TOPSITE + " retornou código HTTP " + responseCode + " (ex: 522). Tentando novamente em 1 hora.");
	            onFetch(TOPSITE, responseCode, new Json("{}", TOPSITE, TYPE));
	        }

	        return this;
	    }
	    catch (Exception e)
	    {
	        if (e.getMessage() != null && e.getMessage().contains("522"))
	        {
	            _log.info(TOPSITE + " temporariamente offline (522). Nova tentativa em 1 hora.");
	        }
	        else if (Configurations.DEBUG)
	        {
	            _log.warn("Erro de conexão com " + TOPSITE + ": " + e.toString());
	        }
	        onFetch(TOPSITE, 522, new Json("{}", TOPSITE, TYPE));
	    }
	    finally
	    {
	        Optional.ofNullable(connection).ifPresent(HttpURLConnection::disconnect);
	    }
	    return null;
	}
}