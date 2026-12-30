# Stage13B — Post-match statistics / 战后统计

The match engine accumulates per-player counters at authoritative mutation points and freezes them in the final Outcome. Both GAME_OVER and the final STATE_SNAPSHOT carry the same optional statistics array. No extra per-tick traffic or client-side reconstruction is used. Existing outcome fields are unchanged. Older servers without statistics still display their result; missing/invalid statistics are explicitly unavailable, not fabricated zeroes.

Final statistics include successful new training and completed construction (excluding initial entities), own losses and surviving entity counts, actual effective enemy HP damage (not overkill), peak/final active population, resources collected and final stock for wood/stone/food/gold/iron. Structures lost/remaining include unfinished construction sites. Enemy defeated/destroyed = the other player's authoritative losses in the two-player match; a commander killed when its garrison keep collapses is counted once. Queued but unspawned units are not trained. Aggregate population differs from unit count where a unit has population cost greater than one.

Result presentation preserves Victory, Defeat and Draw plus the existing fortress collapse cinematic. Match statistics opens a scrollable comparison; Result overview, View battlefield and Return to lobby remain available. Match result reopens the frozen result after viewing the battlefield. Team columns are sorted by slot and identify the local player even with matching factions.

Scope: per-match results only (not saved across sessions or persisted into a match-history database). A reconnect during an active match does not reset server counters; reconnect after match termination remains governed by existing room lifecycle rules. Update both server and client for the full feature.

Acceptance:
- Gather resources, complete a structure and train a worker in an official match.
- Attack and kill units; destroy a structure; surrender or destroy a keep.
- Compare both players' counters and result duration; loss/defeat columns must mirror each other.
- An unfinished training queue and initial entities must not be counted as production.
- Inspect the battlefield, reopen Match result, and return to lobby.
- Check draw outcome if available, and active-match disconnect/reconnect.
- Run the full Maven build and official package check after each stage.

Automated tests cover actual depletion, production, queues, simultaneous lethal effective damage, destroyed keep/garrison loss, unfinished sites, mixed draw, immutability, valid/invalid stats parsing and two-peer TCP terminal consistency. Windows GUI acceptance remains necessary.
