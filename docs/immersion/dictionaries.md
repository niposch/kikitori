# Whose dictionaries

Kikitori looks words up with the Yomitori app, or by itself with Yomitori's lookup built in. What the built-in part is, how the two apps talk, and how they hand over dictionaries, settings and Anki is in Yomitori's [embedding.md](../../yomitori/docs/embedding.md), next to that code.

## Which one is asked

`Yomitori.pick` decides, for each lookup:

1. The user has Kikitori manage its own: the built-in one.
2. Yomitori is installed: Yomitori.
3. Kikitori has dictionaries: the built-in one.
4. Else there's none, and Kikitori asks: at the first start, once on the home screen, and when a word is tapped.

Both are asked in the same way (`Lookup`, `Yomitori`), so nothing else in Kikitori has to know which it is. Below Android 11 there's no built-in one, and words go to another dictionary app.

Someone who'd rather use another dictionary app says so at the first tapped word (*Another app*), and isn't asked again.

## The page

*Settings → Immersion → Dictionaries and Anki* (`DictionariesActivity`) has the two as cards, *With Yomitori* and *Standalone*. The title says which one is in use, as do the top of the immersion settings and the row in the app's, and each card says what's in it. Tapping the other one changes it, and offers to take along what's there.

If the user shares while Kikitori has dictionaries of its own that Yomitori has too, it offers to delete them. If they keep them, a button on the page does it later.

## When Yomitori is uninstalled

The next start shows *Yomitori is missing* (`FirstStartActivity`, its second step alone): download the dictionaries in Kikitori, the same ones if it has the copy of Yomitori's settings; get Yomitori again; or neither. It's shown once. After that the settings say so, and a tapped word asks.

## The submodule

`yomitori/` is Yomitori's repository at one commit. Clone with `--recurse-submodules`, or run `git submodule update --init yomitori`.

To take a newer Yomitori: check the commit out in `yomitori/`, run the tests, commit the submodule here, and say in the changelog what's new in the lookup. A change in Yomitori that doesn't fit fails the build here, and Yomitori's own check on GitHub before that. Commit and push in the submodule first, or others can't get the commit.
