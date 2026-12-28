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
	private static final long ADMIN_TOKEN_REFRESH_MARGIN_MS = 60_000L
	// lifetime assumed if the login answer names no expiry of the token
	private static final long ADMIN_TOKEN_FALLBACK_VALIDITY_MS = 10 * 60_000L

	private static final String FORM = "application/x-www-form-urlencoded"

	// ========= Helper =========

	private String baseUrlJoin(String baseUrl, String path) {
		if (!baseUrl.endsWith("/")) baseUrl += "/"
		if (path.startsWith("/")) path = path.substring(1)
		return baseUrl + path
	}

	private String basicAuth(String user, String pass) {
		return "Basic " + ("${user}:${pass}".getBytes("UTF-8").encodeBase64().toString())
	}

	/**
	 * The web login of the server of an API URL: "https://server/api" -> "https://server/login".
	 */
	private String loginUrl(String apiUrl) {
		return apiUrl.replaceFirst('/+$', '').replaceFirst('/api$', '') + "/login"
	}

	private String formBody(Map<String, String> params) {
		return params.collect { k, v -> URLEncoder.encode(k, "UTF-8") + "=" + URLEncoder.encode(v, "UTF-8") }.join("&")
	}

	/**
	 * A form POST. Katalon sends a text body as application/octet-stream, so the Content-Type header is set here -
	 * without it the server reads no parameter of the body.
	 */
	private RequestObject formPost(String name, String url, Map<String, String> headers, Map<String, String> params) {
		return req(name, "POST", url, headers + ["Content-Type": FORM], formBody(params), FORM)
	}

	/**
	 * @return the parsed JSON, or null if the answer is no JSON (e.g. the login page)
	 */
	private parseJson(String content) {
		try {
			return content ? new JsonSlurper().parseText(content) : null
		} catch (Exception e) {
			return null
		}
	}

	/**
	 * Sends a form POST to the API as the admin account, with its bearer token. A cached token the server
	 * rejects (401, e.g. revoked) is replaced once by a new login.
	 *
	 * @return the response, or null if no admin token could be obtained
	 */
	private ResponseObject sendAsAdmin(String name, String url, Map<String, String> params, String baseUrl,
			String apiuser, String apipass) {
		for (int attempt = 0; attempt < 2; attempt++) {
			String token = createAdminToken(baseUrl, apiuser, apipass)
			if (!token) {
				return null
			}
			ResponseObject resp = WS.sendRequest(formPost(name, url, ["Authorization": "Bearer " + token], params))
			if (resp.getStatusCode() != 401 || attempt > 0) {
				return resp
			}
			KeywordUtil.logInfo("ℹ️ Admin token rejected (401), requesting a new one")
			invalidateAdminToken()
		}
		return null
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

	private RequestObject req(String name, String method, String url, Map<String,String> headers = [:], String body = null,
			String contentType = "text/xml") {
		RequestObject r = new RequestObject(name)
		r.setRestUrl(url)
		r.setRestRequestMethod(method)

		List<TestObjectProperty> hdrs = []
		headers.each { k,v ->
			hdrs.add(new TestObjectProperty(k, ConditionType.EQUALS, v))
		}
		if (!hdrs.isEmpty()) r.setHttpHeaderProperties(hdrs)

		if (body != null) {
			r.setBodyContent(new HttpTextBodyContent(body, "UTF-8", contentType))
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
	 * Returns a bearer token of the admin account. The JSON web login (POST /login with json=1) answers it: from
	 * server version 30 the API takes no password of a server admin, only a token. The token is kept in
	 * GlobalVariable.AdminToken until shortly before it expires (server admins: at most 24 hours).
	 *
	 * The admin account needs no TOTP code, the login no CAPTCHA, and the test client has to be inside
	 * login.admin.iplist if the server sets one.
	 *
	 * @param baseUrl  Base API URL (e.g. "https://server/api"), the login is "https://server/login"
	 * @param apiuser  Admin account username
	 * @param apipass  Admin account password (only sent to the login)
	 * @return the token, or null if the login answered none
	 */
	@Keyword
	def createAdminToken(String baseUrl, String apiuser, String apipass) {
		try {
			String cached = loadCachedAdminToken()
			if (cached) {
				KeywordUtil.logInfo("♻️ Reusing admin token of ${apiuser} (valid until ${new Date(GlobalVariable.AdminTokenValidTo as long)})")
				return cached
			}

			String url = loginUrl(baseUrl)
			KeywordUtil.logInfo("➡️ Requesting admin token for ${apiuser} by login at ${url}")

			ResponseObject resp = WS.sendRequest(formPost("adminLogin", url, ["Accept": "application/json"],
					["Username": apiuser, "Password": apipass, "json": "1"]))
			int code = resp.getStatusCode()
			def json = parseJson(resp.getResponseBodyContent())

			if (code != 200) {
				KeywordUtil.markWarning("⚠️ Admin login failed (HTTP ${code}) for ${apiuser}" + (json?.message ? ": ${json.message}" : ""))
				return null
			}
			String token = json?.account?.token
			if (!token) {
				// a 200 without token is the login page: the login asks for the TOTP code of the account
				KeywordUtil.markWarning("⚠️ Admin login of ${apiuser} answered the login page, no token - TOTP code required?")
				return null
			}

			Long validTo = json.account.tokenValidTo as Long
			GlobalVariable.AdminToken = token
			GlobalVariable.AdminTokenValidTo = validTo ?: System.currentTimeMillis() + ADMIN_TOKEN_FALLBACK_VALIDITY_MS
			KeywordUtil.logInfo("✅ Admin token created for ${apiuser} (valid until ${new Date(GlobalVariable.AdminTokenValidTo as long)})")
			return token
		} catch (Exception e) {
			KeywordUtil.markFailed("❌ Error while creating admin token: " + e.message)
			return null
		}
	}
	/**
	 * Creates an account for the app via REST API: first the bearer token of the admin account
	 * (createAdminToken), then POST /api/accounts?action=store with that token.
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
			KeywordUtil.logInfo("➡️ Creating account for user: ${username}")
			ResponseObject resp = sendAsAdmin("createAccount", "${baseUrl}/accounts?action=store",
					["username": username, "password": password], baseUrl, apiuser, apipass)
			if (resp == null) {
				KeywordUtil.markWarning("⚠️ Account creation failed for user ${username}: no admin token")
				return false
			}

			// check return of api-call
			int code = resp.getStatusCode()
			if (code == 200 || code == 201) {
				KeywordUtil.logInfo("✅ Account successfully created (${code}) for user: ${username}")
				return true
			} else if (code == 409) {
				KeywordUtil.logInfo("ℹ️ Account already exists (${code}) for user: ${username}")
				return true // not an error
			}
			def json = parseJson(resp.getResponseBodyContent())
			KeywordUtil.markWarning("⚠️ Account creation failed (${code}) for user: ${username}" + (json?.message ? ": ${json.message}" : ""))
			return false
		} catch (Exception e) {
			KeywordUtil.markFailed("❌ Error while creating account: " + e.message)
			return false
		}
	}
	/**
	 * Deletes an account via REST API with the bearer token of the admin account (createAdminToken).
	 *
	 * @param baseUrl  Base API URL (e.g. "https://server/api")
	 * @param username Username of the account to delete
	 * @param apiuser  Admin account username (used to obtain the bearer token)
	 * @param apipass  Admin account password (used to obtain the bearer token)
	 * @return true if account deleted (200) or not existing (404), false otherwise
	 */
	@Keyword
	def deleteAccount(String baseUrl, String username, String apiuser, String apipass) {
		try {
			ResponseObject resp = sendAsAdmin("deleteAccount", "${baseUrl}/accounts?action=delete", ["name": username],
					baseUrl, apiuser, apipass)
			int code = resp != null ? resp.getStatusCode() : 0

			if (code == 200 || code == 404) {
				KeywordUtil.logInfo("✅ Account deleted or not existing (${code}): ${username}")
				return true
			}
			KeywordUtil.markWarning("⚠️ Account deletion failed (${resp != null ? code : 'no admin token'}) for user: ${username}")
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