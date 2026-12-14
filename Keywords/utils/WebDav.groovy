package utils

import com.kms.katalon.core.annotation.Keyword
import com.kms.katalon.core.util.KeywordUtil
import com.kms.katalon.core.webservice.keyword.WSBuiltInKeywords as WS
import com.kms.katalon.core.testobject.RequestObject
import com.kms.katalon.core.testobject.TestObjectProperty
import com.kms.katalon.core.testobject.impl.HttpTextBodyContent
import com.kms.katalon.core.testobject.ConditionType
import com.kms.katalon.core.testobject.ResponseObject
import groovy.json.JsonSlurper
import internal.GlobalVariable
import java.nio.file.Files
import java.nio.file.Paths
import java.net.HttpURLConnection

class WebDav {

	// admin bearer token lives in GlobalVariable.AdminToken / AdminTokenValidTo (shared by all test cases of a run)
	private static final int ADMIN_TOKEN_VALIDITY_SECONDS = 1800
	private static final long ADMIN_TOKEN_REFRESH_MARGIN_MS = 60_000L

	// ========= Helper =========

	private String baseUrlJoin(String baseUrl, String path) {
		if (!baseUrl.endsWith("/")) baseUrl += "/"
		if (path.startsWith("/")) path = path.substring(1)
		return baseUrl + path
	}

	private String basicAuth(String user, String pass) {
		return "Basic " + ("${user}:${pass}".getBytes("UTF-8").encodeBase64().toString())
	}

	private getToken(String username, String password) {
		// create API-URL
		String url = "https://mimas.powerfolder.net/login?Username=${username}&Password=${password}&json=1"

		// create request-object
		RequestObject request = new RequestObject("loginRequest")
		request.setRestUrl(url)
		request.setRestRequestMethod("GET")

		// do request
		def response = WS.sendRequest(request)

		// parse JSON
		def json = new JsonSlurper().parseText(response.getResponseBodyContent())

		// extract token
		String token = json.account.token

		println "INFO: erhaltenes Token = ${token}"

		return token
	}


	/**
	 * Returns the admin token from GlobalVariable.AdminToken if it is still valid for at least
	 * the refresh margin, otherwise null.
	 */
	private String loadCachedAdminToken() {
		String token = GlobalVariable.AdminToken as String
		long validTo = GlobalVariable.AdminTokenValidTo as long

		if (token && validTo > System.currentTimeMillis() + ADMIN_TOKEN_REFRESH_MARGIN_MS) {
			return token
		}
		return null
	}

	private void invalidateAdminToken() {
		GlobalVariable.AdminToken = ''
		GlobalVariable.AdminTokenValidTo = 0L
	}

	private RequestObject req(String name, String method, String url, Map<String,String> headers = [:], String body = null) {
		RequestObject r = new RequestObject(name)
		r.setRestUrl(url)
		r.setRestRequestMethod(method)

		List<TestObjectProperty> hdrs = []
		headers.each { k,v ->
			hdrs.add(new TestObjectProperty(k, ConditionType.EQUALS, v))
		}
		if (!hdrs.isEmpty()) r.setHttpHeaderProperties(hdrs)

		if (body != null) {
			r.setBodyContent(new HttpTextBodyContent(body, "UTF-8", "text/xml"))
		}
		return r
	}

	// ========= Keywords =========

	/**
	 * Create Folder (MKCOL). Success 201 (Created) or 405 (Already exists).
	 */
	@Keyword
	def createFolder(String baseUrl, String folderPath, String username, String password) {
		String url = baseUrlJoin(baseUrl, folderPath)
		def r = req("MKCOL", "MKCOL", url, ["Authorization": basicAuth(username, password)])
		def resp = WS.sendRequest(r)
		int code = resp.getStatusCode()
		if (code == 201 || code == 405) {
			KeywordUtil.logInfo("MKCOL ${url} -> ${code}")
			return true
		}
		KeywordUtil.markWarning("MKCOL ${url} -> HTTP ${code}")
		return false
	}

	@Keyword
	def uploadFile(String baseUrl, String remotePath, String username, String password, byte[] data, String contentType = "application/octet-stream") {
		String urlStr = baseUrlJoin(baseUrl, remotePath)
		HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection()
		conn.setRequestMethod("PUT")
		conn.setDoOutput(true)
		conn.setRequestProperty("Authorization", basicAuth(username, password))
		conn.setRequestProperty("Content-Type", contentType)
		conn.setFixedLengthStreamingMode(data.length)

		conn.outputStream.withCloseable { it.write(data) }

		int code = conn.getResponseCode()
		conn.disconnect()

		if (code == 200 || code == 201 || code == 204) {
			KeywordUtil.logInfo("✅ PUT ${urlStr} -> ${code}, uploaded ${data.length} bytes")
			return true
		}
		KeywordUtil.markWarning("⚠️ PUT ${urlStr} -> HTTP ${code}")
		return false
	}

	/**
	 * File/Folder DELETE.
	 */
	@Keyword
	def deletePath(String baseUrl, String path, String username, String password) {
		String url = baseUrlJoin(baseUrl, path)
		def r = req("DELETE", "DELETE", url, ["Authorization": basicAuth(username, password)])
		def resp = WS.sendRequest(r)
		int code = resp.getStatusCode()
		if (code == 200 || code == 204) {
			KeywordUtil.logInfo("DELETE ${url} -> ${code}")
			return true
		}
		KeywordUtil.markWarning("DELETE ${url} -> HTTP ${code}")
		return false
	}

	/**
	 * Rename=move (MOVE). destPath is relative to baseUrl.
	 */
	@Keyword
	def renameOrMove(String baseUrl, String srcPath, String destPath, String username, String password, boolean overwrite = true) {
		String srcUrl = baseUrlJoin(baseUrl, srcPath)
		String dstUrl = baseUrlJoin(baseUrl, destPath)
		def r = req("MOVE", "MOVE", srcUrl, [
			"Authorization": basicAuth(username, password),
			"Destination"  : dstUrl,
			"Overwrite"    : overwrite ? "T" : "F"
		])
		def resp = WS.sendRequest(r)
		int code = resp.getStatusCode()
		if (code == 201 || code == 204) {
			KeywordUtil.logInfo("MOVE ${srcUrl} -> ${dstUrl} -> ${code}")
			return true
		}
		KeywordUtil.markWarning("MOVE ${srcUrl} -> ${dstUrl} -> HTTP ${code}")
		return false
	}

	/**
	 * check if file is created (PROPFIND depth 0). returns 200/207.
	 */
	@Keyword
	def exists(String baseUrl, String path, String username, String password) {
		String url = baseUrlJoin(baseUrl, path)
		def r = req("PROPFIND", "PROPFIND", url,
				["Authorization": basicAuth(username, password),
					"Depth"        : "0"],
				// minimal PROPFIND body
				"""<?xml version="1.0" encoding="utf-8" ?>
                   <d:propfind xmlns:d="DAV:">
                     <d:prop><d:resourcetype/></d:prop>
                   </d:propfind>"""
				)
		def resp = WS.sendRequest(r)
		int code = resp.getStatusCode()
		KeywordUtil.logInfo("PROPFIND ${url} -> ${code}")
		return (code == 200 || code == 207)
	}
	/**
	 * Creates a text file of the given size (in KB) directly in memory,
	 * adds a timestamp header, fills it with readable text, and uploads it via WebDAV.
	 *
	 * @param baseUrl     WebDAV URL
	 * @param remotePath  target path (e.g. "/folder/file.txt")
	 * @param username    username
	 * @param password    password
	 * @param sizeInKB    size of file in kb
	 * @return true if upload was successfull
	 */
	@Keyword
	def createAndUploadTextFile(String baseUrl, String remotePath, String username, String password, int sizeInKB) {
		try {
			int sizeInBytes = sizeInKB * 1024

			// create timestamp
			String timestamp = new Date().format("yyyy-MM-dd HH:mm:ss")
			String header = "### testfile created at: ${timestamp} ###\n\n"

			// create some content
			List<String> sentences = [
				"Dies ist eine automatisch generierte Testdatei für Upload-Tests.",
			]

			StringBuilder sb = new StringBuilder()
			sb.append(header)

			Random rand = new Random()

			// fill up the file with text until wanted size is accomplished
			while (sb.length() < sizeInBytes) {
				String sentence = sentences[rand.nextInt(sentences.size())]
				sb.append(sentence).append("\n")
			}

			// trim to correct size
			String text = sb.toString()
			byte[] data = text.getBytes("UTF-8")

			if (data.length > sizeInBytes) {
				data = Arrays.copyOfRange(data, 0, sizeInBytes)
			}

			// upload file
			boolean success = uploadFile(baseUrl, remotePath, username, password, data, "text/plain")

			if (success) {
				KeywordUtil.logInfo("✅ Uploaded: ${remotePath} (${sizeInKB} KB) at ${timestamp}")
				return true
			} else {
				KeywordUtil.markWarning("⚠️ error uploading for ${remotePath}")
				return false
			}
		} catch (Exception e) {
			KeywordUtil.markFailed("❌ Error with file or upload: " + e.message)
			return false
		}
	}
	/**
	 * Returns a bearer token of the admin (API) account.
	 * The token is created via POST /api/accounts?action=createTokenForAccount (server admin only),
	 * authenticated with basic auth, and kept in GlobalVariable.AdminToken until shortly before it expires.
	 *
	 * @param baseUrl  Base API URL (e.g. "https://server/api")
	 * @param apiuser  Admin account username
	 * @param apipass  Admin account password (only used to request the token)
	 * @return the token, or null if it could not be created
	 */
	@Keyword
	def createAdminToken(String baseUrl, String apiuser, String apipass) {
		try {
			String cached = loadCachedAdminToken()
			if (cached) {
				KeywordUtil.logInfo("♻️ Reusing admin token for ${apiuser} (valid until ${new Date(GlobalVariable.AdminTokenValidTo as long)})")
				return cached
			}

			String url = "${baseUrl}/accounts?action=createTokenForAccount" +
					"&name=${URLEncoder.encode(apiuser, 'UTF-8')}" +
					"&validitySeconds=${ADMIN_TOKEN_VALIDITY_SECONDS}" +
					"&notes=katalon-test"

			KeywordUtil.logInfo("➡️ Requesting admin token for ${apiuser}")

			def resp = WS.sendRequest(req("createTokenForAccount", "POST", url, ["Authorization": basicAuth(apiuser, apipass)]))
			int code = resp.getStatusCode()

			if (code != 200) {
				KeywordUtil.markWarning("⚠️ Admin token creation failed (HTTP ${code}) for ${apiuser}")
				return null
			}

			def json = new JsonSlurper().parseText(resp.getResponseBodyContent())
			if (!json?.token) {
				KeywordUtil.markWarning("⚠️ Admin token response contains no token")
				return null
			}

			GlobalVariable.AdminToken = json.token as String
			GlobalVariable.AdminTokenValidTo = json.validTo as long
			KeywordUtil.logInfo("✅ Admin token created for ${apiuser} (valid until ${new Date(GlobalVariable.AdminTokenValidTo as long)})")
			return GlobalVariable.AdminToken as String
		} catch (Exception e) {
			KeywordUtil.markFailed("❌ Error while creating admin token: " + e.message)
			return null
		}
	}
	/**
	 * Creates an account via REST API, authenticated with a bearer token of the admin account.
	 *
	 * @param baseUrl  Base API URL (e.g. "https://server/api")
	 * @param username Account email
	 * @param password Account password
	 * @param apiuser  Admin account username (used to obtain the bearer token)
	 * @param apipass  Admin account password (used to obtain the bearer token)
	 * @return true if account created (200/201) or (409) account exists already, false otherwise
	 */
	@Keyword
	def createAccount(String baseUrl, String username, String password, String apiuser, String apipass) {
		try {
			// build api-url
			String url = "${baseUrl}/accounts?action=store&username=${URLEncoder.encode(username, 'UTF-8')}&password=${URLEncoder.encode(password, 'UTF-8')}"

			int code = 0
			// 2nd attempt only if a cached token was rejected (revoked / expired on the server)
			for (int attempt = 0; attempt < 2; attempt++) {
				String token = createAdminToken(baseUrl, apiuser, apipass)
				if (!token) {
					return false
				}

				KeywordUtil.logInfo("➡️ Creating account for user: ${username}")

				// create request-obj with bearer auth-header
				RequestObject req = new RequestObject("createAccount")
				req.setRestUrl(url)
				req.setRestRequestMethod("GET")
				req.setHttpHeaderProperties([
					new com.kms.katalon.core.testobject.TestObjectProperty("Authorization", ConditionType.EQUALS, "Bearer " + token)
				])

				// send request
				def resp = WS.sendRequest(req)
				code = resp.getStatusCode()

				if (code == 401 && attempt == 0) {
					KeywordUtil.logInfo("ℹ️ Admin token rejected (401), requesting a new one")
					invalidateAdminToken()
					continue
				}
				break
			}

			// check return of api-call
			if (code == 200 || code == 201) {
				KeywordUtil.logInfo("✅ Account successfully created (${code}) for user: ${username}")
				return true
			} else if (code == 409) {
				KeywordUtil.logInfo("ℹ️ Account already exists (${code}) for user: ${username}")
				return true // not an error
			} else {
				KeywordUtil.markWarning("⚠️ Account creation failed (${code}) for user: ${username}")
				return false
			}
		} catch (Exception e) {
			KeywordUtil.markFailed("❌ Error while creating account: " + e.message)
			return false
		}
	}
	/**
	 * Deletes an account via REST API (admin credentials required).
	 *
	 * @param baseUrl  Base API URL (e.g. "https://server/api")
	 * @param username Username of the account to delete
	 * @return true if account deleted (200) or not existing (404), false otherwise
	 */
	@Keyword
	def deleteAccount(String baseUrl, String username, String apiuser, String apipass) {
		try {
			String url = "${baseUrl}/accounts?action=delete&name=${URLEncoder.encode(username, 'UTF-8')}"
			RequestObject req = req("deleteAccount", "GET", url, ["Authorization": basicAuth(apiuser, apipass)])
			int code = WS.sendRequest(req).getStatusCode()

			if (code == 200 || code == 404) {
				KeywordUtil.logInfo("✅ Account deleted or not existing (${code}): ${username}")
				return true
			}
			KeywordUtil.markWarning("⚠️ Account deletion failed (${code}) for user: ${username}")
			return false
		} catch (Exception e) {
			KeywordUtil.markWarning("⚠️ Error while deleting account: " + e.message)
			return false
		}
	}
	/**
	 * Deletes all top-level folders of the account via WebDAV,
	 * except the special "webdav" folder itself.
	 *
	 * It performs a PROPFIND on the root folder ("/") and deletes each collection (folder)
	 * except "webdav".
	 *
	 * @param baseUrl   Base WebDAV URL (e.g. "https://server.example.com/webdav/user@example.com")
	 * @param username  Account username
	 * @param password  Account password
	 * @return true if all deletions succeeded, false if any failed
	 */
	@Keyword
	def deleteAllFolders(String baseUrl, String username, String password) {
		try {
			String rootUrl = baseUrlJoin(baseUrl, "/")

			// === Step 1: PROPFIND depth=1 (list folders) ===
			def r = req("LIST_ROOT", "PROPFIND", rootUrl,
					[
						"Authorization": basicAuth(username, password),
						"Depth"        : "1"
					],
					"""<?xml version="1.0" encoding="utf-8" ?>
				<d:propfind xmlns:d="DAV:">
					<d:prop><d:displayname/><d:resourcetype/></d:prop>
				</d:propfind>"""
					)
			def resp = WS.sendRequest(r)
			int code = resp.getStatusCode()
			if (code != 207 && code != 200) {
				KeywordUtil.markWarning("⚠️ PROPFIND root failed -> HTTP ${code}")
				return false
			}

			// === Step 2: parse XML (find all folders) ===
			def xml = new XmlSlurper().parseText(resp.getResponseBodyContent())

			def folders = []
			xml.'**'.findAll { it.name() == 'response' }.each { node ->
				def href = node.'href'.text()
				def isCollection = node.'**'.find { it.name() == 'collection' } != null

				// Skip root itself
				if (isCollection) {
					def folderName = href.tokenize("/").findAll { it }?.last()

					// exclude "webdav" itself
					if (folderName && folderName != "webdav") {
						folders << folderName
					}
				}
			}

			if (folders.isEmpty()) {
				KeywordUtil.logInfo("ℹ️ No folders to delete (only 'webdav' exists or empty root) for user ${username}")
				return true
			}

			KeywordUtil.logInfo("🗂 Found ${folders.size()} folders to delete (excluding 'webdav'): ${folders}")

			// === Step 3: delete all folders ===
			boolean allDeleted = true
			folders.each { folder ->
				boolean ok = deletePath(baseUrl, folder, username, password)
				if (!ok) allDeleted = false
			}

			if (allDeleted) {
				KeywordUtil.logInfo("✅ All folders (except 'webdav') deleted successfully for ${username}")
				return true
			} else {
				KeywordUtil.markWarning("⚠️ Some folders could not be deleted for ${username}")
				return false
			}
		} catch (Exception e) {
			KeywordUtil.markFailed("❌ Error deleting folders: ${e.message}")
			return false
		}
	}
}