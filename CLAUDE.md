# ltr8-http — the values an HTTP field carries

A Java library, `io.ltr8.http`, that reads the values an HTTP field carries, each to its RFC: the first is the media
type of RFC 6838, with the parameters of RFC 9110 and the structured suffix of RFC 6839. Its runtime dependencies are
of the ltr8 family alone: it may depend on another ltr8 library, and on nothing outside the family. It has one,
ltr8-unicode-units 1.0.0 (`io.ltr8:ltr8-unicode-units`, module `io.ltr8.unicode.units`), from Maven Central: a text's
length in code points, and the quotation of an argument the caller gave in a message refusing it, are that library's,
and this one holds no copy of them. Where the JDK answers one of those questions alike and faster, ltr8-unicode-units
takes the JDK's answer itself; this library does not go round it.

The JDK has no type for a media type, so the library defines its own, `MediaType`: immutable, equal by type, subtype and
parameter map, its `toString()` the canonical text. `MediaTypeFormat` reads and writes one: `MediaTypeFormat.STANDARD`
has no option set, and `MediaTypeFormat.builder()` builds one that also judges a media type against its options (the
top-level types listed, the RFC 6839 suffixes listed) and refuses one it does not admit with a
`MediaTypeConstraintException`; under `refuseParameters` a media type with a parameter is no text of the format, a
`MediaTypeSyntaxException` for `PARAMETER`. Its builder takes a `ReadRefusal` and a `WriteRefusal`, handed what was
read or what a write was asked to write and then the format, which answer the exception a read or a write throws and
no value; a read takes the caller's `MediaTypeValue`, which makes the result (`readValue`). `HeldMediaTypes` is a
value function that returns the instance it holds where the text spells a media type equal to it. `FieldGrammar`
answers RFC 9110 section 5's grammar of a field as static questions, a token, a field name, a quoted string, a field
value and the elements of a list, and refuses with `FieldSyntaxException`, the field grammar's one kind of refusal;
the media type reads and writes its parameters through the same code.

`Accept` is the value of RFC 9110's `Accept` field: the `MediaRange`s it lists, each with its weight in thousandths, and
`weight(mediaType)`, the weight it gives a media type. `AcceptFormat` reads and writes one, `STANDARD` or built with
`minLength` and `maxLength`; its `readMediaRange` forms read one element alone, by the code that reads each element of
a list. Its refusals are a sealed base of their own, `AcceptParserException`, over `AcceptSyntaxException` and
`AcceptConstraintException`. A range is read by the media
type's own code (`MediaType.parameters`, the name checks) with `*` admitted where a range has it; the list rule is
`FieldGrammar`'s public `listElementStart` and `listElementEnd`, and the weight's grammar `QualityValue`'s, each in that
one place.

The formats, of ltr8-io/ltr8-io-standards#99, replaced the parsers (`MediaTypeParser`, `MediaTypeRefusal`,
`AcceptParser`) and the static reads of `MediaType`, `Accept` and `MediaRange`; the changelog's table maps each of the
released ones to its replacement. A write is judged as a read of the text it writes.

`README.md` is the account a consumer reads. Outstanding work is the hub's issues, and this repository keeps no list
of its own.

This repository is the Java port of the ltr8-http project, one library in several languages, managed from its hub,
`../ltr8-http` (`ltr8-io/ltr8-http`). The hub holds what every port shares: the issues, the conformance suite
(`conformance/`), each question's name in each language (`docs/surface.md`), the differences that are deliberate
(`docs/differences.md`) and the rules of a release (`docs/releasing.md`).

- **No port is the reference.** Two ports that differ are settled by the RFC that defines the value, and never by what
  another port answers.
- **The value's type is the host's, where it has one.** Each value the library reads is answered with the JDK's own
  type for it, preferably an immutable one, and no new type is defined beside it: the library parses strictly itself,
  answers with the JDK's type, and adds what the type lacks as functions over it. Where the JDK has no such type, or
  its type cannot hold the standard's value exactly, the library defines its own. The ports agree in their answers,
  not in their types.
- **A format refuses with a typed syntax exception** that carries a stable reason code and an index, and nothing
  returns null. The reason and the index are the contract between ports; the message is this port's own. A check that
  answers a boolean, with no exception, stands beside each read.
- **A change starts from an issue at the hub**, which commits and pull requests reference as
  `Refs ltr8-io/ltr8-http#N` and never close: an issue that names ports is closed at the hub, when its fix is released
  in every port it names. No issue is opened in this repository, and no pull request is taken from outside the
  project: a change is made across every port at once.
- **The ports agree on `MAJOR.MINOR`, and the patch is this port's own** (ltr8-io/ltr8-io-standards#70). Every port at
  `X.Y` gives the answers of the conformance suite at `X.Y`, which is the hub at the tag `vX.Y.0`, but for the
  differences `docs/differences.md` lists. A minor or major version changes what a caller sees, and is released in
  every port together. A patch fixes this port alone: a defect against the suite, the cost, the build, or packaging
  that Java alone needs and that breaks no dependent. It changes no answer the suite asks for, and moves no other
  port's number. A prerelease, `-SNAPSHOT`, is this port's own and claims no alignment.

The library was first written in the TSON implementation for Java (`litterat/ltr8-io-tson-java`), as its module
`ltr8-http`, and imported from there. A commit imported from there carries an `Imported-from:` trailer naming the
original, and an issue or pull request such a message names is that repository's (`litterat/ltr8-io-tson-java#N`).

## Build

```
scripts/fetch-suite.sh           # the conformance suite at the hub commit SUITE_PIN names, into .suite/
./gradlew build                  # compiles, generates the Javadoc (doclint) and runs the tests
./gradlew parseAllocation        # what each read and write allocates, in the interpreter; `test` runs it
./gradlew test --tests "io.ltr8.http.<a test class>"
./gradlew publishToMavenLocal    # unsigned, and needs no key
scripts/check-line-length.sh     # lines this working tree adds over 125 characters
```

The build compiles for Java 21 on whichever JDK runs it. The tests run on that JDK, so a change is tested on Java 21
and on the latest by running the build under each (`JAVA_HOME`).

JDKs on the development machine are installed with SDKMAN, one directory a version under
`~/.sdkman/candidates/java/` (list it for what is there): `JAVA_HOME=~/.sdkman/candidates/java/<version> ./gradlew build`.

The tests include the project's conformance suite, which `HubVectorsTest` reads through `HubSuite` from
`.suite/cases/`: the hub's `conformance/cases/` at the commit `SUITE_PIN` names, whose `README.md` is the contract the
reader is written to, version 3 of the case format; the reader refuses any other version. `scripts/fetch-suite.sh`
fetches it, from the sibling `../ltr8-http` when that holds the commit and otherwise from GitHub, replaces a `.suite/`
at another commit and leaves one at the pin alone. CI runs it before the build. Without `.suite/`, or with
`.suite/PIN` other than `SUITE_PIN`, the reader fails and says to run the script; it never skips. `.suite/` is ignored
by git and is in no jar. The reader parses the suite with `Json`, a strict JSON reader in the test sources, since the
JDK has none and JUnit stays the tests' one dependency. Moving the pin is a change of its own, and the report gives the
count of cases run and of those skipped, which `HubVectorsTest` asserts, with the cases of each format and shape the
runner judged, `HubVectorsTest.FIGURES`. The skipped are the cases given as octets, which no read of this library takes
and the hub's `docs/differences.md` declares, `octets` the one capability the port lacks. `HubVectorsTest` judges the
media type's format itself, the field grammar's eleven through `FieldGrammarVectors`, and the five of `Accept` and the
list rule through `AcceptVectors`, and a format the reader does not know fails it.

Every question a case is asked calls the library through `Forms.call`, by the signature of a public method, which it
looks up among the class's public methods and invokes, and the question records the name of what it called: the
signature, the type of the text, `a range of` it where the range ends before the sequence does, and `STANDARD` or
`COMMON` where it was called on one. `Forms` holds every public method of the formats, the field grammar and the values,
each asked or set aside with why, both ways against `getMethods()`, and every form it asks is called over the suite. The
case's `HubJudgement.Judgement` compares the library's answer whole: a value, nothing, or a refusal of a kind, its
reason or constraint, its index in code points, its count and its bound, and anything else wrong of it, such as a sink
appended to before a refusal or a caller's refusal handed another text. Each read is asked whole and over a range of
text that a read begun before the range or run past it would take, or end on, over a `String`, a `StringBuilder` and a
`CharBuffer`, through the library's refusal and a caller's; each value read, made from a case's `value` or read again
written through every write and check of the case's format; each `written` read back, by the format that wrote it, as
the value read; and each text written as given. A case of `accept-text` is asked every read of `accept`, of `STANDARD`
and of a format made with no option, the field's text read and written as given, and the write of the value read and
its read back. A walk of a list holds each start to the end before it, and each end past its start and within the
range, so that it ends and fails whatever the library answers. The wrapper, `HubJudgement.judged`, holds the names asked
to those the case's format and shape require (`HubVectorsTest.required`), so a question left out fails. A spelling out
of bounds is found by its rule, the code points of `written` against the case's lengths, and the cases found are held
both ways to the README's list. Its write is refused under the case's options, and `written` is written and read back
by a format of the case's options with each length it breaks lifted: a `max_length`, set or by its default, to the
ceiling of 8,192, and a `min_length` left out.
`HubRunnerTest` proves each comparison: every question of real cases given every kind of wrong answer, and every part of
a case an expected answer rests on planted wrong. It proves the names too: a form swapped for its sibling records
another name; each ranged question, called from 0 or to its sequence's end in place of its range, fails some case; and a
question of a caller's refusal of a refused case throws the caller's own exception. A value is made for a write as the
hub's `docs/surface.md` says: by `MediaType.of`, and by the package-private `MediaRange.read` and `new Accept(List)`,
from a spelling of the runner's own that is not the canonical text.

`MediaTypeParseAllocationTest` runs alone, in the interpreter (`-Xint`), on the task `parseAllocation`, which `test`
depends on: the interpreter allocates exactly what the bytecode does, the same on every run, where C2's figure moves
with what was inlined. It prints each figure the README states and holds it as a ceiling, failing a call only for
allocating more: a figure guards against a regression, and a JDK that allocates less has made none. A change that
moves a figure changes the README with it, the size of a value too, which the test does not hold.

The module is `io.ltr8.http`, exports the one package of that name and requires `io.ltr8.unicode.units`, not
transitively.

## A change

All work goes through a pull request: a branch off `main`, a pull request against `main`, and nothing committed to
`main` directly. A commit to a branch waits for nothing.

A pull request of code is assessed by an agent that did not write it, one given this repository and the pull request
and nothing else, and its assessment is a comment on the pull request. Code is everything but prose: sources, tests,
the build, the workflow and the scripts. A pull request of documentation alone, the Markdown files, needs no
assessment. The hub's manager merges, as a merge commit, when the assessment is clean and CI is green for the head
commit. A finding goes back to the writer, and the pull request is assessed again.

Whoever writes a change does not assess it and does not merge it.

### Before a pull request

Run these and report the results; fix what fails.

1. **Tests for the area, then `./gradlew build`, on Java 21 and on the latest Java installed.** The build compiles for
   21 whichever JDK runs it, and the tests run on that JDK: `JAVA_HOME=<jdk> ./gradlew build` for each. `build` runs
   javadoc, so a dangling `{@link}` fails here. Count the tests that ran from `build/test-results`, not the last line.
2. **A fix's test fails without the fix.** Undo the main-code change in the working tree, rerun the new test, watch it
   fail, restore. Say in the report that you did. A test that passes either way guards nothing.
3. **`scripts/check-line-length.sh main`**: lines the branch adds over 125 *characters*. Long lines already in a
   touched file are not this change's to fix.
4. **Comments in every edited class say why, never what**: the ones the edit made untrue or unnecessary are deleted,
   and none was added to describe the change (Conventions).
5. **`README.md` says what the library now does.** A change a caller can see changes the README in the same pull
   request.
6. **This file's invariants are updated only if an invariant changed**, and each still names the test that holds it.
7. **Check the hub's open issues**, which are the outstanding work (`gh issue list -R ltr8-io/ltr8-http`). Ask of
   *each* "does this branch settle it, or make it false?", not only the issue the work started from, and name each
   one that it does in the report, for the manager. Closing an issue is the hub's.

### The pull request

1. The issue at the hub that the work starts from (`gh issue view <n> -R ltr8-io/ltr8-http`): the defect or the goal,
   with the reproduction, and the durable record of *why*. It exists before the work does. No issue is opened in this
   repository; where the work has none at the hub, say so and wait for it.
2. One commit, or the cadence the manager set; the message ends `Refs ltr8-io/ltr8-http#N`, then the co-author line.
   Never a closing keyword (`Closes`, `Fixes`), in the commit or in the pull request: it would close the hub issue at
   the merge, and an issue that names ports closes when its fix is released in every port it names.
3. `git push -u origin <branch>`, then `gh pr create --base main`.
4. CI, matched to the head commit: `gh pr checks --watch` can return at once with the *previous* commit's finished
   run.

   ```
   SHA=$(git rev-parse HEAD)
   gh run list --commit "$SHA" --json databaseId,status,conclusion
   gh run watch <id> --exit-status        # never piped: a pipe reports the last command's status
   ```

   Report the pull request's link and the conclusion for that SHA. Then stop: the assessment and the merge are not
   the writer's.

## Releasing

A release waits for the owner's word for that version, and it is the one thing here that does. It goes to Maven
Central as one signed archive, and once published it is permanent. A minor or major version is the project's: every
port releases it together, each by its own steps, under the rules of the hub's `docs/releasing.md`, and a port with
nothing to change still releases the number. A patch is this port's own: it is released here alone, by the same steps,
and moves no other port's number. Only Gradle's own plugins take part; the upload is `curl`.

1. A pull request, the release change, sets `version` in `build.gradle.kts` to the release. It heads the changelog's
   `## Unreleased` section with the version and the day, `## <version> - <day>`, and gives the README the coordinates
   with that version, for Gradle and for Maven, in place of "Nothing is released yet". `SUITE_PIN` is already the hub
   commit tagged `vMAJOR.MINOR.0`.
2. CI is green for the release change's merge commit on `main`, matched by its SHA, and that commit, and no other, is
   tagged `v<version>`, on the owner's word.
3. `./gradlew centralBundle`, on that tag, makes `build/central/ltr8-http-<version>-central-bundle.zip`: the jars, the
   POM and the module metadata, each with its signature and checksums. It refuses a snapshot. The signer is the `gpg`
   on the path, with its default key or the one `signing.gnupg.keyName` names in `~/.gradle/gradle.properties`. A
   machine with no keyring passes the private key, ascii-armoured, in `ORG_GRADLE_PROJECT_signingKey` and its
   passphrase in `ORG_GRADLE_PROJECT_signingPassword`.
4. `scripts/upload-central-bundle.sh <the zip>` uploads it, with a Central Portal user token in
   `CENTRAL_TOKEN_USERNAME` and `CENTRAL_TOKEN_PASSWORD`. Maven Central validates the bundle and holds it.
5. The owner publishes the held deployment in the Central Portal. Nothing else publishes it. Where the day Maven
   Central gives the version differs from the changelog's, a pull request corrects the changelog.
6. A pull request sets `version` to the next snapshot and opens a new `## Unreleased` section in the changelog.

## Conventions

- Java 21, and runtime dependencies of the ltr8 family alone; JUnit (Jupiter) for tests only.
- **A comment says why, never what.** The code says what it does and a test's name says what must hold. A comment
  earns its place with the invariant a reader would break or the reason the obvious alternative is wrong. Present
  tense, current contract: no dates, no "used to", no "no longer". An edit deletes the comments it makes untrue.
- Public API (the exported package) is the one place a comment says what: what a caller may pass and what comes back.
  Javadoc and the README describe the RFCs in words that read without them.
- A behaviour is pinned by a test that asserts results exactly, and a fix's test is shown to fail without the fix.
- Lines are at most 125 characters, comments and code.
- No literal control, BOM, NEL, LS or PS character and no lone surrogate in source or tests: `\uXXXX` escapes.
- Every jar carries `LICENSE` and `NOTICE` in its `META-INF`. `LICENSE` is the one every ltr8 repository carries.

## Invariants

Each is easy to break silently; the test that holds it is named.

- **The reason and the index of a refusal are the contract between ports**, and the order a media type is judged
  in decides the reason where text breaks two rules: the `/`, then `MEDIA_RANGE`, then the type and then the subtype,
  each by its length before its characters, then the parameters from the left, each wholly before the next; under
  `refuseParameters` the first parameter is `PARAMETER` at its first character, before any fault of its own
  (`ConfigurableParserTest.aParameterIsRefusedAtItsFirstCharacterBeforeAnyFaultOfItsOwn`). The index
  counts UTF-16 units from the start of the sequence given, a range's into the caller's buffer; `NO_SLASH` alone has
  none, -1. `SyntaxReasonTest.eachRefusalHasItsReasonAndIndex` and `HubVectorsTest`.
- **A text's length is judged before anything else of it**, and is its code points, a lone surrogate one.
  ltr8-unicode-units' `CodePoints.isShorterThan` and `CodePoints.isLongerThan` answer it as two questions, neither
  made from the other, and each reads no more of the text than tells: none of a text of up to its bound in UTF-16
  units, none of one of more than twice it, and between them no further than the answer needs, so a bound of n reads
  at most 2n units (`LengthBoundTest.everyTextIsHeldToItsCodePoints`, `aTextOfUpToItsBoundInUnitsIsNotCounted`,
  `noCharacterIsReadOfATextOfMoreThanTwiceTheBoundInUnits` and `aTextIsCountedNoFurtherThanTheAnswerNeeds`). The
  README's table states the default and the greatest bound: `theReadmeStatesTheBounds`. Each format's
  `maxLengthCeiling()` answers the greatest bound from the constant its builder holds `maxLength` to, so the two
  cannot part: `aFormatAnswersItsCeilingAndATextPastItIsRefusedWithItAsTheBound`.
- **A character of a text is read by `MediaType.charAt`**, never by the sequence's own method, which is an interface call
  in a program that passes sequences of several types, and several times as slow for a `String` (`CharacterReadTest`, over
  the sources).
- **Equality is the RFCs'**: names without ASCII case, parameters a map, a quoted value equal to its token, and only
  `charset`'s value folded, a closed list. `MediaTypeTest.namesFoldAndAQuotedValueEqualsItsToken`,
  `aValueOtherThanCharsetKeepsItsCase` and `parametersAreAMap`.
- **A format judges the text before the options on its value, and those in `Constraint`'s order**: type, then
  suffix. `refuseParameters` is of the text, so a write of a value judges a parameter after its length and before
  them. `ConfigurableParserTest.aSyntaxErrorIsThrownBeforeAnyOptionIsJudged`,
  `theOptionsAreJudgedParametersThenTypeThenSuffix` and
  `aWriteOfAParameterIsRefusedAfterTheLengthAndBeforeTheOptionsOnTheValue`.
- **A list of options is the set it holds**: an unset `types` or `suffixes` admits every media type, and an empty one
  admits none, so `build()` refuses it. `ConfigurableParserTest.anEmptyListAdmitsNoMediaTypeAndBuildsNoFormat`
  and `anyIsAParserWithNoOptionSet`.
- **Nothing is built for a refused media type**: the text and the options are judged in place before the value
  function is called. `tryRead`, `isValid` and `isWritable` never call the format's refusal. A value function may not
  answer null: every read through it, `readValue` and `tryReadValue` alike, throws a `NullPointerException` whose
  message is `the value function answered null`, so an empty `tryReadValue` is always a refusal.
  `CallerFunctionsTest.theValueFunctionIsNotCalledWhereTheTextIsRefused`,
  `theValueFunctionIsNotCalledWhereAConstraintRefuses`, `theFormsThatStateAVerdictConsultNoRefusal` and
  `tryReadValueMakesItsValueWithTheFunctionGiven`.
- **A format keeps the options it was built with**, and a builder changed after it builds another.
  `CallerFunctionsTest.aFormatKeepsTheOptionsItWasBuiltWith`.
- **The forms that do not throw agree with a read.** `SyntaxReasonTest.theFormsThatDoNotThrowAgreeWithParse`, and
  `ConfigurableParserTest.theFormsThatDoNotThrowAgreeWithParse` and `isWritableJudgesAValueAsParseJudgesItsText`.
- **`MediaType.of` judges its components again**, so no arguments a read would not give make a media type.
  `CallerFunctionsTest.ofRefusesWhatIsNotAMediaTypesComponents` and
  `HeldMediaTypesTest.argumentsAParseWouldNotGiveAreRefusedAsMediaTypeOfRefusesThem`.
- **A held media type is returned exactly where `equals` would say so** of the value a read builds, and it is that
  value in every respect but identity. A match skips the format's judgement, so the comparison alone refuses what is
  not a media type. `HeldMediaTypesTest`: `aTextGetsTheInstanceHeldExactlyWhereItsValueIsHeld`,
  `everyCommonMediaTypeInEverySpellingIsTheInstanceHeld`, `theCallersOwnSetComparesParametersAsAMap`,
  `aHeldValueThatIsNoTokenMatchesOnlyWhereItIsQuoted`, `aNameThatHashesAsAHeldOneDoesIsNotIt` and
  `onlyAsciiFoldsIntoAHeldName`.
- **A range of `Accept` is judged as a media type is, by the same code, and a media type answers as it did**: a
  parameter named `q` is a weight only where a range is read, and `MediaType` still refuses a range with
  `MEDIA_RANGE`. `AcceptTest.eachRefusalHasItsReasonAndIndex`, `aMediaTypeStillRefusesARange` and
  `theRfcsTableOfWeightsHolds`, and `HubVectorsTest`. A range read alone answers as its element in a list does:
  `AcceptTest.aRangeReadAloneAnswersAsItsElementInTheList`.
- **A refusal holds nothing of the text** (ltr8-io/ltr8-io-standards#64): no message, field, accessor or cause holds a
  character of it or a value made from it, the media type a constraint refuses included, so that it is safe to log.
  A message states the reason, the index and a name's length, or a length's count and bound; only an argument the
  caller gave, a type or suffix listed to the builder, is quoted. `RefusalHoldsNothingOfTheTextTest`, which runs
  every refused text down every path: a new path is a new row, and `noRefusalOfAcceptHoldsAPieceOfTheTextOrACause`
  its rows of `Accept` and a range alone; `FieldGrammarTest.aRefusalHoldsNothingOfTheText` for the field grammar. A
  refusal for a length carries its count beside its bound, read and write, the library's and a caller's alike:
  `LengthCountTest`.
- **A media type's parameters are read by `FieldGrammar`'s code, not by a copy of it**, so a quoted value and a
  quoted string answer alike, character for character, reason for reason and index for index, and the one choice of
  `obs-text`, `FieldGrammar.OBS_TEXT`, decides both.
  `FieldGrammarTest.aQuotedStringIsJudgedAsAMediaTypesQuotedValueIs` and
  `aValueIsWrittenAsATokenWhereItIsOneAndQuotedOtherwise`.
- **No method of a format's refusal has a default**, and none is a functional interface: one that answered only
  `syntax` would be reached for a text past the length bound. `FormatSurfaceTest`.
- **A write's refusal is text-only**: it is handed the text of what was asked to be written and never the value, the
  caller's `String`, the range written by parts, and a value's canonical text, spelled only where an option refuses
  it; each whole, its indexes counted from its start. A value refused for `PARAMETER` hands the index a read of its
  canonical text gives (`ConfigurableParserTest.aCallersWriteRefusalIsHandedTheTextAndTheIndexItsReadGives`).
  A refusal of the length, read or write, is handed the count and the bound, and a write's no text. Each method has a
  use the README's table states; one with none goes. A read's refusal is handed the very sequence the read was given.
  `FormatTest.aReadRefusalIsHandedWhatTheParsersIs`, `aWriteRefusalIsHandedWhatTheWriteWasAskedToWriteAndItsAnswerIsThrown`,
  `HubVectorsTest`, `AcceptVectors`, `FormatSurfaceTest`.
- **A format's write appends the text its read gives back as the same value, and refuses where that read would**,
  through the write refusal, appending nothing; its length is counted as the text it would write.
  `FormatTest.aMediaTypeWrittenReadsBackAnEqualMediaTypeUnderEveryFormatThatAdmitsIt`,
  `aWriteRefusesWhereItsReadWouldAndAppendsNothing`, `theLengthAWriteJudgesIsThatOfTheTextItWrites`, and
  `HubVectorsTest`, whose every accepted case is written to its `written`. A format's members are those
  `FormatSurfaceTest` lists, and a caller binds them by rule (`tie.TsonTieTest`).
- **A value a format reads is a value it writes, for every option but the bound on the length**: the bound judges the
  text read, and the canonical text may be outside it. A media type's and a range's canonical text is never longer
  than the text read, and an `Accept`'s can be, by its `", "` joins. `isWritable` answers as the write would, and
  `readString` with `write(sink, String)` always goes both ways.
  `FormatTest.aMediaTypeReadIsWrittenByTheSameFormatButWhereItsCanonicalTextIsShorterThanMinLength`,
  `aValueReadIsRefusedByItsOwnFormatWhereItsCanonicalTextIsOutsideTheBounds`, and `HubVectorsTest`, which writes the
  suite's thirteen spellings out of bounds by the rule and holds them to the README's list.
- **The module requires `java.base` and `io.ltr8.unicode.units` alone, neither transitively**: no type of
  ltr8-unicode-units is in the public surface (`PublicSurfaceTest`).
- **The public names are exactly those `PublicSurfaceTest` lists**: the public types, their members, the media type's
  fifteen reasons and four constraints, the field grammar's ten reasons, and `Accept`'s fourteen reasons and two
  constraints, so that nothing is added unnoticed. The test does not read the hub's `docs/surface.md`: a change to a
  public name is a change to that page too.
- **Over the README's inputs, a read that succeeds allocates its value and only what the README names beyond it, and
  a refusal only what the README names**, each figure held as a ceiling, so the size of a value itself is not held. They
  are of one object layout, which `parseAllocation` sets, since JDK 27's default differs, and a thrown refusal's of a
  stack made up to a fixed depth, since the runner's is not. A message is built without `String.format`, whose
  `Formatter` allocates differently on each JDK.
  `MediaTypeParseAllocationTest` and `FormatParseAllocationTest`, on `parseAllocation`.
