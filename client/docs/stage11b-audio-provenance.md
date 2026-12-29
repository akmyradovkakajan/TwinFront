# Stage11B audio source and review record (2026-12-29)

All eight runtime WAV files are derived from original generated audio requested specifically for Lords Of Kings through the Sound plugin, not sampled from existing games or songs.

| Asset | Source / request | Processing |
|---|---|---|
| menu.wav | 60-second original instrumental medieval Anatolian/Byzantine-inspired menu atmosphere, oud, ney, bowed strings and frame drum | PCM16 stereo 44.1 kHz, level normalization, start/end fades |
| confirm.wav | isolated UI wood/latch click in generated 15-second multi-cue source | cut 0–0.65 s |
| sword.wav | steel/shield clang in same original multi-cue source | cut 2.2–3.25 s |
| arrow.wav | bow/arrow release cue | cut 4.7–5.7 s |
| cannon.wav | historical cannon report cue | cut 7.25–8.95 s |
| construction.wav | construction hammer cue | cut 9.7–10.7 s |
| gather.wav | pickaxe/dirt cue | cut 12.18–13.35 s |
| result.wav | separate original 3-second neutral match-ending bronze chime | normalize, fade and convert |

All one-shots have short edge fades and measured peak headroom; runtime PCM format is uniform. Source/continuation pairs were saved privately during production and are not gameplay dependencies. No external music or recording has been fetched. Decoding, sample counts, levels and separation of generated waveform cues were verified. Audible content could not be directly auditioned in this environment; team should listen to each effect within the real game, confirm fit and provenance/rights, and record actual approval before release. See stage11b-audio-validation.txt for measured levels.
