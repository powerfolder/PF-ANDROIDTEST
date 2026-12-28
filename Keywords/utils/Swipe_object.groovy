package utils

import static com.kms.katalon.core.checkpoint.CheckpointFactory.findCheckpoint
import static com.kms.katalon.core.testcase.TestCaseFactory.findTestCase
import static com.kms.katalon.core.testdata.TestDataFactory.findTestData
import static com.kms.katalon.core.testobject.ObjectRepository.findTestObject
import static com.kms.katalon.core.testobject.ObjectRepository.findWindowsObject

import com.kms.katalon.core.annotation.Keyword
import com.kms.katalon.core.checkpoint.Checkpoint
import com.kms.katalon.core.cucumber.keyword.CucumberBuiltinKeywords as CucumberKW
import com.kms.katalon.core.mobile.keyword.MobileBuiltInKeywords as Mobile
import com.kms.katalon.core.model.FailureHandling
import com.kms.katalon.core.testcase.TestCase
import com.kms.katalon.core.testdata.TestData
import com.kms.katalon.core.testobject.TestObject
import com.kms.katalon.core.webservice.keyword.WSBuiltInKeywords as WS
import com.kms.katalon.core.webui.keyword.WebUiBuiltInKeywords as WebUI
import com.kms.katalon.core.windows.keyword.WindowsBuiltinKeywords as Windows

import internal.GlobalVariable

public class Swipe_object {

	// swipes to bring an element into view before giving up
	private static final int MAX_SCROLL_SWIPES = 5

	@Keyword
	def swipe(TestObject obj) {
		// Verify element exists
		Mobile.verifyElementExist(obj, 5)
		Mobile.delay(1)

		// Calculate swipe coordinates
		int startX = Mobile.getElementLeftPosition(obj, 5) + 200
		int endX = Mobile.getElementLeftPosition(obj, 5) - 100
		int y = Mobile.getElementTopPosition(obj, 5)

		// Perform swipe
		Mobile.swipe(startX, y, endX, y)
		Mobile.delay(1)
	}

	/**
	 * Scrolls the page down until obj is visible, at most MAX_SCROLL_SWIPES swipes: for elements below the visible part
	 * of the screen, such as the version at the end of My account. Returns whether obj is visible; the next step on obj
	 * fails when it is not.
	 * call via: CustomKeywords.'utils.Swipe_object.scrollDownTo'(findTestObject('...'))
	 */
	@Keyword
	def scrollDownTo(TestObject obj) {
		int x = Mobile.getDeviceWidth().intdiv(2)
		int height = Mobile.getDeviceHeight()
		for (int i = 0; i < MAX_SCROLL_SWIPES; i++) {
			if (Mobile.verifyElementVisible(obj, 2, FailureHandling.OPTIONAL)) return true
			// finger from the lower to the upper part of the screen: the page scrolls down
			Mobile.swipe(x, (int) (height * 0.75), x, (int) (height * 0.25))
			Mobile.delay(1)
		}
		return Mobile.verifyElementVisible(obj, 2, FailureHandling.OPTIONAL)
	}
}


