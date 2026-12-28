"""Keep the preview route and its isolated HTTP factory wired to all three media paths."""
from pathlib import Path

root = Path('app/src/main/java/com/lagradost/cloudstream3')
fragment = (root / 'ui/nimivue/NimivueBrowseFragment.kt').read_text()
assert 'OutlinedCard(onClick = { model.episode(entry) }' in fragment
assert 'GeneratorPlayer.newInstance(generator, 0)' in fragment
assert 'navigate(R.id.global_to_navigation_player, args)' in fragment
player = (root / 'ui/player/CS3IPlayer.kt').read_text()
assert '(link as? NimivuePlayerLink)?.transport?.factory()' in player
assert 'val onlineSourceFactory = nimivueFactory ?:' in player
assert 'nimivueFactory ?: createOnlineSource(sub.headers, interceptor)' in player
assert 'nimivueFactory ?: createOnlineSource(audio.headers, interceptor)' in player
assert player.count('nimivueFactory = nimivueFactory,') == 2
assert 'engine = tryCreateEngine(context, simpleCacheSize)' in player
generator = (root / 'ui/nimivue/NimivuePlayerGenerator.kt').read_text()
assert 'playback.verify(plan.session)' in generator
assert 'override fun getId(index: Int): Int? = null' in generator
print('Nimivue preview player route, isolated transport and unchanged host fallback verified.')
