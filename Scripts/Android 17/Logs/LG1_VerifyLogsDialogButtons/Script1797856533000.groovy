import static com.kms.katalon.core.testcase.TestCaseFactory.findTestCase
import static com.kms.katalon.core.testobject.ObjectRepository.findTestObject
import com.kms.katalon.core.mobile.keyword.MobileBuiltInKeywords as Mobile
import com.kms.katalon.core.model.FailureHandling as FailureHandling
import com.kms.katalon.core.testobject.TestObject as TestObject
import com.kms.katalon.core.webui.keyword.WebUiBuiltInKeywords as WebUI
import internal.GlobalVariable as GlobalVariable

/*
 * PFM-511: logs in my account
 * 1. open my account
 * 2. check that the logs entry is present and open it
 * 3. check that the logs dialog shows its buttons
 * 4. close the logs dialog, logout
 */

// get info about qa-system
CustomKeywords.'utils.Startup_app.loadCredsIntoGlobals'("katalon.txt")

// start up app
CustomKeywords.'utils.Startup_app.install'(GlobalVariable.AppName)

// login if not logged in
if (Mobile.verifyElementExist(findTestObject('LoginScreen/LoginButton'), 5, FailureHandling.OPTIONAL)) {
	CustomKeywords.'utils.Process_login.login'(GlobalVariable.ServerURL, GlobalVariable.userid, GlobalVariable.password)
}

// 1. open my account
Mobile.tap(findTestObject('MainScreen/ThreeDots'), 45)
Mobile.tap(findTestObject('ThreeDotsMenu/MyAccount'), 45)
Mobile.delay(2)

// 2. scroll down to the logs entry and open it
TestObject logsEntry = findTestObject('Logs/LogsEntry')
int x = Mobile.getDeviceWidth().intdiv(2)
int height = Mobile.getDeviceHeight()
for (int i = 0; i < 5 && !Mobile.verifyElementVisible(logsEntry, 2, FailureHandling.OPTIONAL); i++) {
	Mobile.swipe(x, (int) (height * 0.75), x, (int) (height * 0.25))
	Mobile.delay(1)
}
Mobile.verifyElementVisible(logsEntry, 5)
Mobile.tap(logsEntry, 30)
Mobile.delay(3)

// 3. check logs dialog buttons
Mobile.verifyElementExist(findTestObject('Logs/LogsTracingToggle'), 10)
Mobile.verifyElementExist(findTestObject('Logs/LogsSupportPackageButton'), 10)
Mobile.verifyElementExist(findTestObject('Logs/LogsCloseButton'), 10)

// 4. close logs dialog and go back to home
Mobile.tap(findTestObject('Logs/LogsCloseButton'), 30)
Mobile.delay(2)
Mobile.pressBack()
Mobile.delay(2)

// logout and close app
WebUI.callTestCase(findTestCase('Android 17/Logout/Logout'), [:], FailureHandling.CONTINUE_ON_FAILURE)
