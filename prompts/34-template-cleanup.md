# Remove template leftovers and add a .mailmap

**Approved on:** PENDING — proposed in the PR of branch `task/HH-102-template-cleanup`
**Approved by:** PENDING team review
**Used for:** deleting unused files of the project template and grouping the git identities of each member

## Prompt

The prompt was written in Spanish and is kept verbatim below (NFR-07 asks to preserve the exact prompt). It was the
fourth task of a longer audit prompt whose shared methodology part (develop up to date, one `task/` branch per ticket,
prompt file before coding, small Conventional Commits citing the prompt, tests with Testcontainers PostgreSQL and
Playwright, run what CI runs, show the diff before the push, PR into `develop` with a Copilot review and no merge) is
already the process of `AGENTS.md`. Summary in English: "Delete `TestController.java` (GET /api/hello),
`TestLink.tsx`, `TestLinkPro.tsx` (and their tests), `examples.ts` and `assets/react.svg` after checking with grep
that nothing uses them. Remove the leftover JaCoCo rule `<minimum>0.50</minimum>` from `backend/pom.xml` and keep only
the 90% ones. Check that coverage stays above 90%. Add a root `.mailmap` grouping the aliases of each member."

```text
### 4. HH-102 – Limpiar restos de la plantilla y la configuración residual
- Borra `backend/.../controller/TestController.java` (GET /api/hello), `frontend/src/components/TestLink.tsx`, `TestLinkPro.tsx` (y sus tests), `frontend/src/examples.ts` y `frontend/src/assets/react.svg`, después de comprobar con grep que no se usan en ningún sitio.
- En `backend/pom.xml`, quita la regla residual de JaCoCo `<minimum>0.50</minimum>` (línea ~311) y deja solo las del 90%.
- Comprueba que la cobertura sigue por encima del 90% después de borrar.
- Añade un `.mailmap` en la raíz que agrupe los alias de cada miembro (Albert / Albert Mora Costillo; mjimenezco10; viicc21 / VegaBuildTools; jriberaif / Joan Ribera Fuster). Pregúntame los emails exactos o sácalos de `git log --format='%an <%ae>' | sort -u`.
```

## Notes

* The JaCoCo rule with `<minimum>0.50</minimum>` was **kept**: it is not leftover config but the per-class floor (50%
  of the lines of every class) decided in `20-coverage-threshold.md` and documented in `DEVELOPMENT.md`, next to the
  90% rules of the whole backend. The author confirmed keeping it.
* The `.mailmap` groups the identities as the prompt lists them, confirmed by the author.
* Not removed (still used): `backend/src/main/resources/templates/logout.html` and `IndexController`'s `POST /logout`
  view, another template leftover that needs its own ticket.
