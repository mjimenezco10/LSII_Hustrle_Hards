# Accessibility rules in SonarQube

**Approved on:** 2026-12-01 (review of [PR #77](https://github.com/mjimenezco10/LSII_Hustrle_Hards/pull/77), squash-merged into `develop`)
**Approved by:** @jriberaif in [PR #77](https://github.com/mjimenezco10/LSII_Hustrle_Hards/pull/77)
**Used for:** activating the SonarQube rules tagged `accessibility` and fixing the issues they report in the frontend

## Prompt

The prompts were written in Catalan and are kept verbatim below (NFR-07 asks to preserve the exact prompt). The first
one included a pasted note about SonarQube's accessibility rules. Summary in English: "Does Sonar work on localhost? I
would like to activate the accessibility rules of the quality profile" and, after the analysis, "Yes, fix them in a
new branch and commit it".

```text
El sonar funciona en local host?? i m'agradaria activar aixo

SonarQube / SonarCloud (el mateix que ja coneixes):
Si ja el fas servir, ja té regles d'accessibilitat integrades per a HTML, React (JSX), Angular i Vue. Només has
d'assegurar-te que al teu Quality Profile estiguin activades les regles etiquetades amb accessibility (com ara imatges
sense alt, formularis sense label, rols ARIA invàlids, etc.). No has d'instal·lar res nou.
```

```text
si, arregla'ls en una branca nova, i fes commit a aixo
```

## Notes

* Local SonarQube 26.11: a `ProTube` quality profile for TypeScript and JavaScript, set as default, with the 35 rules
  tagged `accessibility` active (the built-in *Sonar way core* has 20, *extended* 32, *comprehensive* 35). The profile
  lives in the SonarQube volume, not in the repo; SonarCloud needs the same profile set up in its UI.
* The analysis found 27 accessibility issues, all in the frontend. Fixed:
  * `role="status"` → `<output>` (implicit `status` role); success/error feedback split into `<output>` and
    `<p role="alert">`.
  * `<ul role="group">` of the theme and language menus → `<fieldset>`; the age gate `role="region"` → `<section>`.
  * Share dialog: native `<dialog open>`; the click-outside area is a separate mouse-only button (keyboard users have
    Escape and the close button), so no non-interactive element gets click handlers.
  * Search suggestions: chosen on `mousedown` (the keyboard picks them from the input), no `onClick` on the option.
  * Star rating: the `mouseleave` handler moved from the `radiogroup` to a plain wrapper.
  * Video card preview: `tabIndex={-1}` with `aria-hidden`. Reply form: focus from an effect instead of `autoFocus`.
* Not fixed: S4084 (`<video>` without a captions `<track>`): there are no caption files to serve. Mark it as accepted
  in SonarQube with that reason, or add captions in a future story.
* Accessible names and roles did not change, so the unit and E2E tests keep their queries; only the Share dialog test
  clicks the new outside area.
