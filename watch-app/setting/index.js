AppSettingsPage({
  build(props) {
    const key = 'nav.settings'
    let saved = {}
    try { saved = JSON.parse(props.settingsStorage.getItem(key) || '{}') } catch (_) {}
    const save = (field, value) => props.settingsStorage.setItem(
      key,
      JSON.stringify({ ...saved, [field]: value }),
    )
    return Section({
      title: 'Bip Max Nav',
      description: 'Leave relay fields blank to use the built-in simulated route.',
    }, [
      Select({
        label: 'Travel mode',
        value: saved.mode || 'MOTORCYCLE',
        options: [
          { name: 'Motorcycle', value: 'MOTORCYCLE' },
          { name: 'Cycling', value: 'BICYCLE' },
        ],
        onChange: (value) => save('mode', value),
      }),
      TextInput({
        label: 'Relay URL',
        placeholder: 'https://your-relay.example.com',
        value: saved.relayUrl || '',
        onChange: (value) => save('relayUrl', value.trim()),
      }),
      TextInput({
        label: 'Pairing code',
        placeholder: 'Six-character code',
        value: saved.sessionCode || '',
        onChange: (value) => save('sessionCode', value.trim().toUpperCase()),
      }),
      Text({ paragraph: true }, [
        'Prototype alert distances: motorcycle 500/200/50 m; cycling 200/75/20 m. Keep the Zepp app allowed to run in the background.',
      ]),
    ])
  },
})
