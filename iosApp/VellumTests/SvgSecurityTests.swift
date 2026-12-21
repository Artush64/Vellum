import XCTest
@testable import Vellum

final class SvgSecurityTests: XCTestCase {
    // 1. Valid CSS inside CDATA <style> (e.g. Adobe Illustrator exports) is preserved after validation.
    func testValidCssInsideCdataStyleIsPreserved() throws {
        let svg = """
        <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100">
          <style type="text/css"><![CDATA[.cls-1 { fill: #2f62d6; stroke: url(#grad1); }]]></style>
          <rect class="cls-1" x="10" y="10" width="80" height="80"/>
        </svg>
        """

        let sanitized = try SvgSecurity.sanitizeSvg(svg)
        XCTAssertTrue(sanitized.contains("<style>"))
        XCTAssertTrue(sanitized.contains(".cls-1 { fill: #2f62d6; stroke: url(#grad1); }"))
        XCTAssertTrue(sanitized.contains("</style>"))
    }

    // 2. Unsafe CSS inside CDATA <style> is stripped completely while keeping the sanitized <svg>.
    func testUnsafeCssInsideCdataStyleIsStripped() throws {
        let unsafePayloads = [
            "@import url(https://evil.example/x.css); .cls-1 { fill: red; }",
            ".cls-1 { background: url(https://evil.example/a.png); }",
            ".cls-1 { background: ur/*x*/l(javascript:alert(1)); }"
        ]

        for payload in unsafePayloads {
            let svg = """
            <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100">
              <style><![CDATA[\(payload)]]></style>
              <rect x="0" y="0" width="10" height="10"/>
            </svg>
            """

            let sanitized = try SvgSecurity.sanitizeSvg(svg)
            XCTAssertTrue(sanitized.contains("<style></style>"), "Expected unsafe CDATA style stripped for: \(payload)")
            XCTAssertFalse(sanitized.contains("evil.example"))
            XCTAssertFalse(sanitized.contains("javascript:"))
            XCTAssertFalse(sanitized.contains("@import"))
        }
    }

    // 3. Split CDATA blocks and mixed text + CDATA inside <style> are buffered atomically before validation.
    func testSplitCdataAndMixedTextInsideStyleAreBufferedAtomically() throws {
        let splitUnsafeCdata = """
        <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100">
          <style><![CDATA[@imp]]><![CDATA[ort url(https://evil.example/x.css);]]></style>
        </svg>
        """
        let sanitizedSplitUnsafe = try SvgSecurity.sanitizeSvg(splitUnsafeCdata)
        XCTAssertTrue(sanitizedSplitUnsafe.contains("<style></style>"))
        XCTAssertFalse(sanitizedSplitUnsafe.contains("evil.example"))
        XCTAssertFalse(sanitizedSplitUnsafe.contains("@import"))

        let mixedUnsafe = """
        <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100">
          <style>.a { background: u<![CDATA[rl(https://evil.example/a.png)]]> }</style>
        </svg>
        """
        let sanitizedMixedUnsafe = try SvgSecurity.sanitizeSvg(mixedUnsafe)
        XCTAssertTrue(sanitizedMixedUnsafe.contains("<style></style>"))
        XCTAssertFalse(sanitizedMixedUnsafe.contains("evil.example"))

        let splitValidCdata = """
        <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100">
          <style><![CDATA[.cls-1 { fill: ]]><![CDATA[#112233; }]]></style>
        </svg>
        """
        let sanitizedSplitValid = try SvgSecurity.sanitizeSvg(splitValidCdata)
        XCTAssertTrue(sanitizedSplitValid.contains(".cls-1 { fill: #112233; }"))
    }

    // 4. Ordinary non-CDATA <style> content continues to follow the exact same rules.
    func testOrdinaryNonCdataStyleRemainsFunctional() throws {
        let validSvg = """
        <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100">
          <style>.cls-2 { stroke: #444; }</style>
        </svg>
        """
        let sanitizedValid = try SvgSecurity.sanitizeSvg(validSvg)
        XCTAssertTrue(sanitizedValid.contains(".cls-2 { stroke: #444; }"))

        let unsafeSvg = """
        <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100">
          <style>@import url(https://evil.example/a.css);</style>
        </svg>
        """
        let sanitizedUnsafe = try SvgSecurity.sanitizeSvg(unsafeSvg)
        XCTAssertTrue(sanitizedUnsafe.contains("<style></style>"))
        XCTAssertFalse(sanitizedUnsafe.contains("@import"))
    }

    // 5. CDATA inside disallowed elements is completely dropped.
    func testCdataInsideDisallowedElementIsDropped() throws {
        let svg = """
        <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100">
          <script><![CDATA[alert(1)]]></script>
          <rect x="0" y="0" width="10" height="10"/>
        </svg>
        """
        let sanitized = try SvgSecurity.sanitizeSvg(svg)
        XCTAssertFalse(sanitized.contains("script"))
        XCTAssertFalse(sanitized.contains("alert(1)"))
    }
}
