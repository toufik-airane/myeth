![myeth — Watch-only ETH tracker for Android](docs/images/myeth.png)

**myeth** shows the combined value of your ETH across Ethereum mainnet addresses in USD or EUR. You only need public addresses. No account, wallet connection, or private keys.

<p align="center">
  <a href="docs/images/welcome.png"><img src="docs/images/welcome.png" width="32%" alt="Welcome screen with the Add addresses button"></a>
  <a href="docs/images/portfolio.png"><img src="docs/images/portfolio.png" width="32%" alt="24-hour ETH value chart and balances for two labeled wallets"></a>
  <a href="docs/images/settings.png"><img src="docs/images/settings.png" width="32%" alt="Settings with EUR selected, fingerprint lock, RPC endpoint and background updates"></a>
</p>
<p align="center"><sub>Captured on Android with two public example addresses. Select a screenshot to enlarge it.</sub></p>

## Track your ETH

1. Tap **Add addresses** and paste one or more Ethereum addresses, separated by commas or new lines. Tap a wallet to give it a label.
2. Choose **24H**, **7D**, **30D**, or **All**. Drag across the chart to see the value at a particular time. Dashed segments are estimates.
3. Tap the eye to hide balances. Turn on **Fingerprint lock** in Settings to require a fingerprint or another strong biometric when you return.

The chart tracks native ETH only. It shows portfolio value, not investment returns: transfers and changes to your watchlist also affect the total.

## Privacy and data sources

Your watchlist, labels, and history stay on your device. There are no analytics or cloud backups. Two services handle lookups:

| Service | What it receives |
| --- | --- |
| Ethereum RPC ([PublicNode](https://ethereum.publicnode.com/) by default) | Your IP address and the addresses you check. You can use your own HTTPS endpoint in Settings. |
| [Coinbase Exchange](https://docs.cdp.coinbase.com/exchange/reference/exchangerestapi_getproductticker) | Your IP address and requests for ETH/USD or ETH/EUR prices. It never receives your wallet addresses. |

myeth refreshes every five minutes while open. **Hourly background updates** are optional and run when Android allows.

## Build and run

Use **JDK 17** and **Android SDK Platform 35**. The app runs on Android 8.0 (API 26) or newer.

```sh
git clone https://github.com/toufik-airane/myeth.git
cd myeth
./gradlew :app:assembleDebug
```

The APK is at `app/build/outputs/apk/debug/app-debug.apk`. To install on a connected device or emulator, run `./gradlew :app:installDebug`. Run the unit tests with `./gradlew :app:testDebugUnitTest`.

The app uses [DM Sans](app/src/main/assets/DM-Sans-OFL.txt) under the SIL Open Font License 1.1.
