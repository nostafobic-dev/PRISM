package dev.nostafobic.qefto

import dev.nostafobic.qefto.design.tr

/**
 * First-time trust for the hub's HTTPS address (brief §9). The hub's certificate is signed by QEFTO's own
 * certificate authority, which lives only on this phone, so each other device has to trust it once. Nothing
 * here weakens verification: the user installs the public `.cer` and compares its fingerprint.
 */
internal object HubTrust {
    enum class Platform(val label: String) { Android("Android"), Windows("Windows"), Mac("Mac"), Apple("iPhone"), Linux("Linux") }

    const val FILE = "Qefto-Local-Hub.cer"

    val WHY get() = tr("On https:// addresses, browsers say “Your connection is not private” until they trust this phone. The hub's certificate " +
        "comes from Qefto's own certificate authority, made on this phone, not from a public website authority. " +
        "Install its public certificate once on each device you connect; it holds no private key.")

    /**
     * 2.0.1 part 4 (owner: "browsers keep the Trust step, with a small note telling the user why"): QEFTO phones prove
     * the hub with the pairing code ([HubPake]); a browser can't.
     */
    val PHONES get() = tr("Qefto phones don't need this: their pairing code also proves it's this phone. A browser can't " +
        "check that, so the certificate is how it knows.")

    /** 2.0.1 part 4 (item 18): the hub's name ([HubName]) and when to fall back to the address. */
    val NAME get() = tr("If the name doesn't open, use the address with numbers: some networks and older phones (Android 11 " +
        "and earlier) can't look names up.")

    /** beta71 (N-161): what browsers on plain http:// should know. */
    val PLAIN get() = tr("On Wi-Fi and the hotspot, browsers connect without encryption, so there's no warning page. Others on " +
        "the same network could see or change what you send. For private files, use the Qefto app: it always encrypts. Tailscale " +
        "and other VPNs encrypt it too.")

    /** 2.1.1 (N-410): in its place with "Encrypted browsers only" on. */
    val ONLY get() = tr("The browser warns about the certificate until it trusts this phone. The steps are below.")

    /** The https:// form of the hub's plain local addresses (same port: the hub answers both). */
    fun secureAddresses(urls: List<String>): List<String> = urls.filter { it.startsWith("http://") }.map { "https://" + it.removePrefix("http://") }

    /** "AB:CD:…" (32 bytes) as four lines of eight bytes, easier to compare by eye. */
    fun fingerprintLines(fingerprint: String): List<String> =
        fingerprint.split(':').filter { it.isNotBlank() }.chunked(8).map { it.joinToString(":") }

    /** The same fingerprint as the plain hex that `certutil`, `shasum` and `sha256sum` print for the `.cer` file. */
    fun plainHex(fingerprint: String) = fingerprint.replace(":", "").lowercase()

    fun steps(platform: Platform): List<String> = when (platform) {
        Platform.Android -> listOf(
            tr("Send {} to the other phone with Share certificate, or copy it over USB.", FILE),
            tr("On that phone open Settings and search for “CA certificate” (usually Security › More security settings › " +
                "Encryption & credentials › Install a certificate › CA certificate)."),
            tr("Tap Install anyway, unlock, and pick {}. Android only allows this in Settings; no app can do it for you.", FILE),
            tr("Check it: Encryption & credentials › Trusted credentials › User › Qefto Local Hub Root shows the SHA-256 " +
                "fingerprint. It must match the one here."),
            tr("Chrome, Edge and Samsung Internet then open the hub address. Firefox also needs Settings › About Firefox " +
                "(tap the logo 5 times) › Secret settings › Use third party CA certificates."),
        )
        Platform.Windows -> listOf(
            tr("Copy {} to the computer (Export .cer, then USB or your usual way).", FILE),
            tr("Check it first: in PowerShell run  certutil -hashfile {} SHA256  and compare with the fingerprint here " +
                "(Windows prints it in lower case without colons).", FILE),
            tr("Double-click the file › Install Certificate › Current User › Place all certificates in the following store › " +
                "Browse › Trusted Root Certification Authorities › Next › Finish, then Yes to the warning."),
            tr("Restart Chrome or Edge and open the hub address."),
            tr("Firefox: Settings › Privacy & Security › Certificates › View Certificates › Authorities › Import, and tick " +
                "“Trust this CA to identify websites”."),
        )
        Platform.Mac -> listOf(
            tr("Copy {} to the Mac (Export .cer, then AirDrop from another Apple device, USB or your usual way).", FILE),
            tr("Check it first: in Terminal run  shasum -a 256 {}  and compare with the fingerprint here.", FILE),
            tr("Double-click the file and add it to the login keychain."),
            tr("In Keychain Access open Qefto Local Hub Root › Trust › When using this certificate: Always Trust, then close " +
                "the window and enter your password."),
            tr("Safari, Chrome and Edge then open the hub address. Firefox: Settings › Privacy & Security › Certificates › " +
                "View Certificates › Authorities › Import, and tick “Trust this CA to identify websites”."),
        )
        Platform.Apple -> listOf(
            tr("Get {} onto the iPhone or iPad (for example AirDrop from a Mac, or open it from Files or Mail) and allow " +
                "the profile download.", FILE),
            tr("Settings › General › VPN & Device Management › Qefto Local Hub Root. Tap More Details and compare the SHA-256 " +
                "fingerprint with the one here, then go back, tap Install and enter your passcode."),
            tr("Turn it on: Settings › General › About › Certificate Trust Settings › Qefto Local Hub Root. iOS doesn't " +
                "trust an installed certificate for websites until you do this."),
            tr("Safari and Chrome then open the hub address."),
        )
        Platform.Linux -> listOf(
            tr("Copy {} to the computer (Export .cer, then USB or your usual way).", FILE),
            tr("Check it first: run  sha256sum {}  and compare with the fingerprint here.", FILE),
            tr("Chrome or Chromium: open chrome://certificate-manager › Local certificates › Installed by you › " +
                "Trusted certificates › Import, and choose the file (older versions: Settings › Privacy and security › " +
                "Security › Manage certificates › Authorities › Import, and allow it to identify websites)."),
            tr("Firefox: Settings › Privacy & Security › Certificates › View Certificates › Authorities › Import, and tick " +
                "“Trust this CA to identify websites”."),
            tr("Reload the hub address."),
        )
    }
}
