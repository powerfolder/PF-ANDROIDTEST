import static com.kms.katalon.core.checkpoint.CheckpointFactory.findCheckpoint
import static com.kms.katalon.core.testcase.TestCaseFactory.findTestCase
import static com.kms.katalon.core.testdata.TestDataFactory.findTestData
import static com.kms.katalon.core.testobject.ObjectRepository.findTestObject
import static com.kms.katalon.core.testobject.ObjectRepository.findWindowsObject
import com.kms.katalon.core.checkpoint.Checkpoint as Checkpoint
import com.kms.katalon.core.cucumber.keyword.CucumberBuiltinKeywords as CucumberKW
import com.kms.katalon.core.mobile.keyword.MobileBuiltInKeywords as Mobile
import com.kms.katalon.core.model.FailureHandling as FailureHandling
import com.kms.katalon.core.testcase.TestCase as TestCase
import com.kms.katalon.core.testdata.TestData as TestData
import com.kms.katalon.core.testng.keyword.TestNGBuiltinKeywords as TestNGKW
import com.kms.katalon.core.testobject.TestObject as TestObject
import com.kms.katalon.core.webservice.keyword.WSBuiltInKeywords as WS
import com.kms.katalon.core.webui.keyword.WebUiBuiltInKeywords as WebUI
import com.kms.katalon.core.windows.keyword.WindowsBuiltinKeywords as Windows
import internal.GlobalVariable as GlobalVariable
import org.openqa.selenium.Keys as Keys



import com.kms.katalon.core.configuration.RunConfiguration

// load credentials for the test environment
CustomKeywords.'utils.Startup_app.loadCredsIntoGlobals'("katalon.txt")

// start up app
CustomKeywords.'utils.Startup_app.install'(GlobalVariable.AppName)

// proceed login not logged in
if (Mobile.verifyElementExist(findTestObject('LoginScreen/LoginButton'), 5, FailureHandling.OPTIONAL)) {
	CustomKeywords.'utils.Process_login.login'(GlobalVariable.ServerURL,GlobalVariable.userid, GlobalVariable.password)
}

// click on three dot menu
Mobile.tap(findTestObject('MainScreen/ThreeDots'), 45)

// select my account from three dot menu
Mobile.verifyElementExist(findTestObject('ThreeDotsMenu/MyAccount'), 5)
Mobile.tap(findTestObject('ThreeDotsMenu/MyAccount'), 45)
Mobile.delay(2)

// clicking on upgrade account button
Mobile.verifyElementExist(findTestObject('Settings/UpgradeAccountButton'), 5)
Mobile.tap(findTestObject('Settings/UpgradeAccountButton'), 45)
Mobile.delay(10)

// the purchase page opens in the in-app browser: its Close button shows. The page itself (powerfolder logo) is not
// checked: the WebView of the in-app browser reports no page content to Appium (Android System WebView 150)
Mobile.verifyElementExist(findTestObject('Settings/InAppBrowserCloseButton'), 15)

Mobile.tap(findTestObject('VerifyCreatedFileNames/CloseButton'),30)
Mobile.delay(5)

// go to home - toplvl
Mobile.swipe(50, 530, 200, 530)
Mobile.delay(2)

//logout and close app
WebUI.callTestCase(findTestCase('Android 17/Logout/Logout'), [:], FailureHandling.CONTINUE_ON_FAILURE)
