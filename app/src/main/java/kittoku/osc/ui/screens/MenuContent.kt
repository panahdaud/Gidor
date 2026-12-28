package kittoku.osc.ui.screens

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.vector.ImageVector
import kittoku.osc.data.APP_DISPLAY_VERSION

enum class MenuPage(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val group: String,
) {
    HOW_TO("How To", "10 practical guides", Icons.Outlined.MenuBook, "Support"),
    FAQ("FAQ", "Common questions", Icons.Outlined.HelpOutline, "Support"),
    CONTACT("Contact", "gidor.co · info@gidor.co", Icons.Outlined.Email, "Support"),

    FEATURES("Features", "VPN Gate server capabilities", Icons.Outlined.StarOutline, "VPN Gate"),
    LIMITS("Limits", "Service & relay constraints", Icons.Outlined.Speed, "VPN Gate"),
    WARRANTIES("Warranties & No Warranties", "Disclaimer & AS-IS terms", Icons.Outlined.Gavel, "VPN Gate"),

    PRIVACY_POLICY("Privacy Policy", "How your data is handled", Icons.Outlined.PrivacyTip, "Legal & App"),
    TERMS("Terms", "Conditions of use", Icons.Outlined.Description, "Legal & App"),
    ABOUT("About", "Overview & standards", Icons.Outlined.Info, "Legal & App"),
    VERSION("Version", "v$APP_DISPLAY_VERSION · Check for updates", Icons.Outlined.NewReleases, "Legal & App"),
}

@Immutable
data class InfoSection(
    val heading: String,
    val body: String,
    val bullets: List<String> = emptyList(),
)

@Immutable
data class FaqItem(
    val question: String,
    val answer: String,
)

@Immutable
data class HowToArticle(
    val number: Int,
    val title: String,
    val readTime: String,
    val summary: String,
    val steps: List<String>,
)

internal object MenuContent {

    val privacySections = listOf(
        InfoSection(
            heading = "Overview",
            body = "This app is an SSTP VPN client designed to connect your device to SoftEther/VPN Gate public relay servers or any custom SSTP endpoint you choose. We do not require account registration, sell personal data, or embed advertising SDKs.",
        ),
        InfoSection(
            heading = "Data Stored Locally on Your Device",
            body = "All settings, saved server profiles, split-tunneling app lists, and optional diagnostic logs are stored strictly inside your device's private app storage. Nothing is uploaded to our servers.",
            bullets = listOf(
                "Connection profiles (hostname, port, username, password, TLS preferences)",
                "App routing rules and custom DNS entries",
                "Optional log files written only to a folder you explicitly select",
            ),
        ),
        InfoSection(
            heading = "Third-Party Relay Servers (VPN Gate)",
            body = "When connecting to public relay servers fetched from the directory, your encrypted traffic exits through volunteer-operated computers participating in the VPN Gate academic research network (vpngate.net). Each relay operator and VPN Gate maintain connection logs as required for abuse prevention and research.",
        ),
        InfoSection(
            heading = "Network Requests Made by the App",
            bullets = listOf(
                "Server list fetch from the configured directory endpoint",
                "Public IP lookup (e.g., api.ipify.org) solely to display your active exit IP on the Connect screen",
                "Speed test requests (Cloudflare speed endpoints) only when you explicitly tap Run Test",
                "Version & changelog check against GitHub Releases (panahdaud/Gidor) only when you tap Check for Update",
            ),
            body = "The app makes only the minimal requests necessary for its core features:",
        ),
        InfoSection(
            heading = "Contact",
            body = "For privacy questions or requests, reach out to info@gidor.co or visit https://gidor.co.",
        ),
    )

    val termsSections = listOf(
        InfoSection(
            heading = "Acceptance of Terms",
            body = "By installing or using this application, you agree to these terms and to follow all applicable laws and network policies in your jurisdiction.",
        ),
        InfoSection(
            heading = "Acceptable Use",
            body = "You are solely responsible for all activity carried out over VPN connections you initiate. You must not use this app or any connected relay server for:",
            bullets = listOf(
                "Illegal activity, fraud, harassment, or distribution of malware",
                "Unauthorized access, scanning, or denial-of-service attacks",
                "Copyright infringement or spam transmission",
                "Abusing volunteer-operated public relay bandwidth",
            ),
        ),
        InfoSection(
            heading = "Public Servers & Availability",
            body = "Public SSTP relays are provided by independent volunteers via VPN Gate. Servers may go offline, rotate IP addresses, slow down, or become unreachable without prior notice.",
        ),
        InfoSection(
            heading = "Modifications & Termination",
            body = "We may update app features, terms, or supported server lists at any time. Continued use after updates constitutes acceptance of the revised terms.",
        ),
    )

    val faqItems = listOf(
        FaqItem(
            "Why did my connection fail or get stuck on Connecting?",
            "Public volunteer servers occasionally reach capacity or go offline. Tap \"Try Next Server\" right below the Connect button to automatically disconnect and try the next available node.",
        ),
        FaqItem(
            "Which username and password do public servers use?",
            "All public VPN Gate SoftEther/SSTP servers automatically use username \"vpn\" and password \"vpn\". The app sets these automatically whenever you pick a server.",
        ),
        FaqItem(
            "Why does the Assigned IP show a public IP instead of 10.x.x.x?",
            "Android's VPN interface internally assigns a private tunnel address (often in the 10.x.x.x range). This app resolves and displays your real public exit IP so you can confirm the location and IP websites actually see.",
        ),
        FaqItem(
            "Why aren't servers without a port listed?",
            "SSTP requires an explicit TCP port to establish the TLS tunnel. Any directory entry missing a valid port in its softether_hostname field is automatically filtered out to prevent failed connections.",
        ),
        FaqItem(
            "How do I pick only Japan or Korea servers?",
            "By default, the app picks a random Japan or Korea node on startup. You can also tap \"Random JP/KR\" on the Connect screen or filter by the JP / KR chip on the Servers tab.",
        ),
        FaqItem(
            "Can I exclude specific apps from the VPN?",
            "Yes. Open Settings → Routing & Split Tunneling → enable App-Based Rule, choose Allowed or Disallowed mode, and select the apps.",
        ),
        FaqItem(
            "Does this app keep a copy of my browsing history?",
            "No. The app itself does not collect or transmit browsing history. However, public VPN Gate volunteer relays maintain standard connection logs for abuse prevention.",
        ),
        FaqItem(
            "Why is my VPN speed slower than my normal internet?",
            "Speed depends on the volunteer server's home or data-center upload bandwidth, current active sessions, and physical distance. Sort the Servers tab by Ping or Speed and run the built-in Speed Test to compare nodes.",
        ),
        FaqItem(
            "How do I save my favorite server setup?",
            "Open the Profiles tab and tap Save. You can also export or import profiles as JSON files (note: exported JSON includes passwords in plain text).",
        ),
        FaqItem(
            "How do I check for app updates?",
            "Open the hamburger menu in the top-left corner, select Version, and tap Check for Update to compare your installed v$APP_DISPLAY_VERSION against the latest Gidor release on GitHub.",
        ),
    )

    val howToArticles = listOf(
        HowToArticle(
            number = 1,
            title = "Quick Connect & Switching Servers",
            readTime = "1 min",
            summary = "Establish your first encrypted SSTP tunnel in seconds.",
            steps = listOf(
                "Launch the app. When no server is configured yet, a random Japan or Korea SSTP server is automatically selected for you with vpn/vpn credentials.",
                "On the Connect screen, tap the central power button.",
                "On first use, approve Android's VPN permission prompt.",
                "Wait for the status badge to transition from NEGOTIATING to TUNNEL SECURE.",
                "Check the Assigned Public IP card to confirm your active exit IP.",
            ),
        ),
        HowToArticle(
            number = 2,
            title = "Using Try Next Server When a Node Fails",
            readTime = "1 min",
            summary = "Hop effortlessly to the next available relay without digging through lists.",
            steps = listOf(
                "If a server times out, stalls on Connecting, or feels congested, tap \"Try Next Server\" directly underneath the Connect button.",
                "The app cleanly disconnects the current attempt, selects the next valid server in the directory, and automatically initiates a fresh connection.",
                "Watch the Live Activity section to track each attempt and confirm when the new tunnel comes online.",
            ),
        ),
        HowToArticle(
            number = 3,
            title = "Filtering & Sorting Servers by Ping and Speed",
            readTime = "2 min",
            summary = "Find the fastest, lowest-latency relay for your region.",
            steps = listOf(
                "Open the Servers tab from the bottom navigation bar.",
                "Use the top chip bar to filter by All, JP / KR, or any specific country.",
                "Tap the Ping, Speed, Score, or Sessions sort chips to rank candidates.",
                "Use the search bar to find a specific country, IP, or port.",
                "Tap any server card to select it immediately and return to the Connect screen.",
            ),
        ),
        HowToArticle(
            number = 4,
            title = "Saving, Loading & Backing Up Profiles",
            readTime = "2 min",
            summary = "Preserve custom SSTP setups and transfer them between devices.",
            steps = listOf(
                "Configure your preferred server and protocol options in Settings.",
                "Go to the Profiles tab and tap Save.",
                "Enter a memorable name and confirm. Existing profiles with the same name are overwritten.",
                "Tap any saved profile card to load it instantly.",
                "Use Export to write a JSON backup or Import to restore one. Clear sensitive passwords before sharing exported files.",
            ),
        ),
        HowToArticle(
            number = 5,
            title = "Configuring Split Tunneling (Per-App Rules)",
            readTime = "2 min",
            summary = "Control exactly which apps route through the VPN tunnel.",
            steps = listOf(
                "Open the Settings tab and scroll to Routing & Split Tunneling.",
                "Toggle App-Based Rule on.",
                "Choose Allowed (only checked apps use VPN) or Disallowed (checked apps bypass VPN).",
                "Tap Select Apps, search or toggle Show Background Apps if needed, and check the desired apps.",
                "Reconnect the VPN so the new Android VpnService routing rules apply.",
            ),
        ),
        HowToArticle(
            number = 6,
            title = "Running a Live Speed Test Over the VPN",
            readTime = "1 min",
            summary = "Measure real ping, download, and upload throughput on the active tunnel.",
            steps = listOf(
                "Connect to a VPN server on the Connect screen.",
                "Scroll to the Speed Test card and tap Run Test.",
                "Wait as the app measures latency (ms), download (Mbps), and upload (Mbps) sequentially.",
                "Compare results with the Live Send / Receive rate monitor above it.",
                "If speeds are low, tap Try Next Server and re-test to find a quicker relay.",
            ),
        ),
        HowToArticle(
            number = 7,
            title = "Setting Custom DNS Servers",
            readTime = "2 min",
            summary = "Override DNS resolvers for faster lookups or custom filtering.",
            steps = listOf(
                "Open Settings → DNS Server.",
                "Enable Use Custom DNS.",
                "Tap Custom DNS Address and enter an IPv4 resolver such as 1.1.1.1 or 8.8.8.8.",
                "Reconnect the VPN tunnel. Packets sent to your custom DNS address are routed securely through the VPN.",
            ),
        ),
        HowToArticle(
            number = 8,
            title = "Configuring Auto-Reconnect & Recovery",
            readTime = "2 min",
            summary = "Recover automatically from temporary Wi-Fi or cellular drops.",
            steps = listOf(
                "Open Settings → Reconnection.",
                "Switch Auto Reconnect on.",
                "Set Retry Count (e.g., 3–5 attempts) to control how many times the client retries.",
                "Set Retry Interval in seconds (e.g., 10 seconds) so mobile networks have time to stabilize between attempts.",
            ),
        ),
        HowToArticle(
            number = 9,
            title = "Using HTTP Proxy & Custom SNI",
            readTime = "3 min",
            summary = "Connect from restricted office or campus networks.",
            steps = listOf(
                "Open Settings → HTTP Proxy and enable Use HTTP Proxy if your network requires an outbound proxy.",
                "Enter Proxy Hostname, Port, and optional Proxy Username/Password.",
                "If a firewall inspects TLS server names, open SSL / TLS Layer, enable Use Custom SNI, and enter your desired SNI hostname.",
                "Save the setup as a Profile so you can toggle between restricted and open networks quickly.",
            ),
        ),
        HowToArticle(
            number = 10,
            title = "Saving & Reviewing Connection Logs",
            readTime = "2 min",
            summary = "Capture protocol diagnostics when troubleshooting handshake issues.",
            steps = listOf(
                "Open Settings → Diagnostics & Logs.",
                "Toggle Save Connection Log on.",
                "Tap Log Directory and pick a folder where Android grants write access.",
                "Reproduce the connection issue, then disconnect and open the generated log_osc_*.txt file in any text viewer.",
                "Send relevant non-sensitive error lines to info@gidor.co if you need support.",
            ),
        ),
    )

    val limitsSections = listOf(
        InfoSection(
            heading = "Volunteer-Operated Infrastructure",
            body = "VPN Gate (vpngate.net) servers are hosted by independent volunteers around the world as part of an academic research experiment by the University of Tsukuba, Japan — not a commercial data-center fleet.",
        ),
        InfoSection(
            heading = "No Artificial Data Caps, Variable Speeds",
            body = "VPN Gate itself does not enforce monthly data quotas, but real-world throughput and latency fluctuate continuously based on each volunteer host's internet line and number of simultaneous users.",
        ),
        InfoSection(
            heading = "Key Service Limits",
            bullets = listOf(
                "Uptime is best-effort — any server may disconnect, reboot, or disappear permanently without warning.",
                "Public IP addresses can rotate or be shared by many users, which may trigger CAPTCHAs or blocks on some websites.",
                "Connection logs (source IP, timestamp, protocol, and destination metadata) are retained by VPN Gate and relay operators for abuse prevention, typically for at least 3 months.",
                "Not a strict \"zero-log\" anonymity network; avoid relying on volunteer relays for high-risk anonymity.",
                "No built-in commercial features such as dedicated static IPs, priority lanes, or 24/7 enterprise SLAs.",
                "SSTP ports (including 443 and non-standard ports) may still be throttled or filtered by certain ISPs or corporate firewalls.",
            ),
            body = "Keep the following constraints in mind:",
        ),
    )

    val featuresSections = listOf(
        InfoSection(
            heading = "VPN Gate (vpngate.net) Server Capabilities",
            body = "VPN Gate provides free, open-access public VPN relay servers designed to resist censorship, traverse NAT/firewalls, and protect traffic on untrusted Wi-Fi.",
        ),
        InfoSection(
            heading = "Core Server Features",
            bullets = listOf(
                "Global distributed network of volunteer-operated relay nodes across Japan, Korea, North America, Europe, and more.",
                "Multi-protocol support including MS-SSTP, SoftEther SSL-VPN, OpenVPN, and L2TP/IPsec.",
                "MS-SSTP tunnels traffic over HTTPS (TLS/TCP, commonly port 443), making it resilient against restrictive firewalls.",
                "Public IP masking — websites see the exit relay's IP address instead of your ISP address.",
                "Encrypted transport between your device and the relay server.",
                "No registration required — connect directly using shared credentials (username: vpn, password: vpn).",
                "Continuously updated live telemetry including ping, throughput, session count, uptime, and score.",
            ),
            body = "Highlights of the connected relay network:",
        ),
        InfoSection(
            heading = "App-Side Enhancements",
            bullets = listOf(
                "Automatic filtering of entries without a valid softether_hostname port.",
                "Random Japan/Korea default selection with one-tap Try Next Server failover.",
                "Live public exit IP resolution, real-time Send/Receive transfer rate monitor, and built-in Speed Test.",
                "Per-app split tunneling, custom DNS, HTTP proxy, custom SNI, and auto-reconnect.",
            ),
            body = "Built right into this Android client:",
        ),
    )

    val warrantiesSections = listOf(
        InfoSection(
            heading = "Provided \"AS-IS\" Without Warranty",
            body = "Both this client and the VPN Gate (vpngate.net) public relay network are provided strictly \"AS-IS\" and \"AS-AVAILABLE\", without warranties of any kind — express, implied, or statutory.",
        ),
        InfoSection(
            heading = "No Warranties Include",
            bullets = listOf(
                "No guarantee of uninterrupted uptime, availability, speed, or low latency.",
                "No warranty of fitness for a particular purpose, merchantability, or non-infringement.",
                "No guarantee that volunteer-operated relays are free from errors, downtime, packet loss, or regional restrictions.",
                "No guarantee of complete anonymity or immunity against third-party tracking, browser fingerprinting, or legal requests.",
            ),
            body = "Specifically:",
        ),
        InfoSection(
            heading = "Service Changes & Limitation of Liability",
            body = "Because VPN Gate is an academic research project operated out of the University of Tsukuba alongside independent volunteers, the service may be modified, suspended, or terminated at any time without prior notice. Neither the relay operators nor the app developers are liable for any direct, indirect, incidental, or consequential damages arising from use or inability to use the service.",
        ),
        InfoSection(
            heading = "User Responsibility",
            body = "You assume full risk when routing traffic through third-party public relay nodes. Always use HTTPS/end-to-end encryption for sensitive data such as banking, credentials, and private messaging.",
        ),
    )

    val aboutSections = listOf(
        InfoSection(
            heading = "Modern Gidor VPN Client",
            body = "A clean, minimal, high-precision Android SSTP VPN client engineered for fast connection switching, real-time visibility, license-key flexibility, and zero clutter.",
        ),
        InfoSection(
            heading = "Standard VPN App Highlights",
            bullets = listOf(
                "TLS-encrypted MS-SSTP tunneling powered by Android's native VpnService API.",
                "No advertisements, no trackers, and no forced account sign-ups.",
                "Transparent real-time telemetry: public exit IP, live Rx/Tx transfer rates, active activity log, and built-in speed test.",
                "Full power-user controls: SSL version & cipher pinning, custom SNI, HTTP proxy, MTU/MRU tuning, custom DNS, CIDR routes, and per-app split tunneling.",
                "Quick Settings Tile support and local JSON profile backup/restore.",
            ),
            body = "Engineered for reliability and clarity:",
        ),
        InfoSection(
            heading = "Protocol & Network Credits",
            body = "Gidor builds on an open-source MS-SSTP protocol engine and connects to public SoftEther/SSTP relay servers from the VPN Gate Academic Experiment Project (vpngate.net), University of Tsukuba.",
        ),
    )
}
