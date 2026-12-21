package utils
import com.kms.katalon.core.annotation.Keyword
import com.kms.katalon.core.mobile.keyword.MobileBuiltInKeywords as Mobile
import com.kms.katalon.core.model.FailureHandling
import com.kms.katalon.core.testobject.TestObject
import static com.kms.katalon.core.testobject.ObjectRepository.findTestObject
import internal.GlobalVariable


class Process_login {

	// swipes to bring "Log out" into view on My account before giving up
	private static final int MAX_LOGOUT_SWIPES = 5

	/**
	 * Performs the login in the app
	 * call via: CustomKeywords.'utils.Process_login.login'(serverurl,username, password)
	 */
	@Keyword
	def login(String serverurl, String username, String password){
		Mobile.delay(2)
		Mobile.tap(findTestObject('LoginScreen/ServerURLTMP'), 30)
		Mobile.setText(findTestObject('LoginScreen/enterServerURL'), serverurl, 30)
		Mobile.delay(2)
		Mobile.setText(findTestObject('LoginScreen/EnterEmail'), username, 30)
		Mobile.delay(2)
		Mobile.setText(findTestObject('LoginScreen/InputPassword'), password, 30)
		Mobile.tap(findTestObject('LoginScreen/LoginButton'), 45)
		Mobile.delay(3)
		Mobile.tap(findTestObject('LoginScreen/HomeIcon'), 30)
	}

	/**
	 * Logout of the current user, app stays open on the login screen
	 * call via: CustomKeywords.'utils.Process_login.logout'()
	 */
	@Keyword
	def logout(){
		Mobile.tap(findTestObject('MainScreen/ThreeDots'), 45)
		Mobile.tap(findTestObject('ThreeDotsMenu/MyAccount'), 45)
		tapLogout()
		Mobile.tap(findTestObject('Settings/LogoutConfirmationYes'), 30)
		Mobile.delay(3)
		Mobile.verifyElementExist(findTestObject('LoginScreen/LoginButton'), 30)
	}

	/**
	 * Taps "Log out" on My account. The button may sit below the visible part of the screen: swipes up until it
	 * shows, at most MAX_LOGOUT_SWIPES times.
	 * call via: CustomKeywords.'utils.Process_login.tapLogout'()
	 */
	@Keyword
	def tapLogout(){
		TestObject logoutButton = findTestObject('Settings/LogoutButton')
		int x = Mobile.getDeviceWidth().intdiv(2)
		int height = Mobile.getDeviceHeight()
		for (int i = 0; i < MAX_LOGOUT_SWIPES && !Mobile.verifyElementVisible(logoutButton, 2, FailureHandling.OPTIONAL); i++) {
			// finger from the lower to the upper part of the screen: the page scrolls down
			Mobile.swipe(x, (int) (height * 0.75), x, (int) (height * 0.25))
			Mobile.delay(1)
		}
		Mobile.tap(logoutButton, 45)
	}
}
