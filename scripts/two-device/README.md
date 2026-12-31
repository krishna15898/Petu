# Petu two-device lab

Follow [cloud setup](../../docs/super-app/CLOUD-UI-TESTING.md#two-device-emulator-setup)
and [two-device acceptance](../../docs/super-app/FUNCTIONAL-TESTING.md#two-device-sharing-acceptance).

On an NFC-capable image, `./lab nfc-only` isolates NFC by enabling airplane mode
and turning off Wi-Fi and Bluetooth. Check all three adapter states after the
radios settle. Report emulator contact and physical taps separately.
