# Fix the .mailmap so every member has one line

**Approved on:** PENDING — proposed in the PR of branch `fix/mailmap-authors`
**Approved by:** PENDING team review
**Used for:** grouping the git identities (name and email) of each team member in the `.mailmap`, after checking every
raw identity of the history against the GitHub account that verified its email (second audit, 11/12, section 7; the
Jira ticket will be created later)

## Prompt

The prompt was written in Spanish and is kept verbatim below (NFR-07 asks to preserve the exact prompt). Summary in
English: "Fix the .mailmap added by HH-102 (PR #90): the alias `Albert <…VegaAlbert…>` is assigned to Albert Mora but
belongs to Albert Vega, `VegaBuildTools <avegaa@…>` is assigned to viicc21 but also belongs to Albert Vega, and the
@edu emails of Joan and Víctor are not grouped with their accounts. Keep the two header comments and leave exactly the
given entries. List the raw identities first and ask about any that is not in the table. Check that `git shortlog -sne
--all` shows 5 lines with the right totals and that `git blame` of MediaCleanupListener shows Albert Vega."

```text
Vamos a corregir la .mailmap de ProTube. Todavía no tiene ticket de Jira: lo creará después un compañero y entonces añadiremos su número al título del PR. Sigue estrictamente la metodología del proyecto.

## Antes de empezar
1. Lee AGENTS.md, CLAUDE.md, README.md, prompts/README.md, prompts/TEMPLATE.md y la .mailmap actual (la añadió HH-102, PR #90). Sus reglas mandan sobre este prompt.
2. Hazme un resumen corto de las convenciones que vas a seguir y espera mi OK.

## Metodología
- `git checkout develop && git pull`, y crea la rama `fix/mailmap-authors` (sin ticket, como `fix/swagger-behind-nginx`, #85). Nunca hagas push a develop ni a main.
- Antes de tocar nada, guarda este prompt en `prompts/NN-fix-mailmap.md` siguiendo TEMPLATE.md. NN = siguiente número libre: mira develop actualizado y las ramas remotas (`git fetch`). El 42 está reservado para HH-116 y el 43 para HH-117, así que será el 44 si nadie más lo ha cogido. No repitas número.
- Commits en Conventional Commits y en inglés, sin ticket, p. ej. `chore: group the commits of every member in the .mailmap`, con la línea `AI-assisted: prompts/NN-fix-mailmap.md` en el cuerpo. NO añadas `Co-Authored-By: Claude` ni otra atribución a Claude en commits ni PR.
- Es un cambio solo de la .mailmap y del prompt: no toques nada más. No hace falta ejecutar los tests, pero el CI tiene que pasar en el PR.
- Antes del push, enséñame el diff y el resultado de `git shortlog -sne --all` y espera mi OK.
- Descripción del PR CORTA: Context (una línea: auditoría v2 del 11/12, sección 7), enlace al prompt, What changes (un párrafo), un checklist `- [x]` con lo que se comprueba y How to test (`git shortlog -sne --all`). `gh` no está instalado: dame el título y la descripción para crearlo desde la web. No hagas merge.

## Tarea: que la .mailmap agrupe bien los commits de cada miembro
La .mailmap actual tiene dos errores y le falta un tercer cambio:
- Asigna el alias `Albert <146471424+VegaAlbert@users.noreply.github.com>` a Albert Mora Costillo, pero es otra persona: **Albert Vega**.
- Asigna `VegaBuildTools <avegaa@edu.tecnocampus.cat>` a viicc21 (Víctor), pero también es de **Albert Vega**.
- No agrupa los emails `@edu` de Joan y de Víctor con sus cuentas.
Resultado actual de `git shortlog -sne --all`: Albert Mora 68, Víctor 68 (en dos líneas), Joan en dos líneas, y Albert Vega no aparece.

Identidades comprobadas con GitHub (la API de commits enlaza cada email con la cuenta que lo tiene verificado):

| Email del commit | Cuenta de GitHub | Persona |
|---|---|---|
| `79996549+albertm49@users.noreply.github.com` | albertm49 | Albert Mora Costillo |
| `146471424+VegaAlbert@users.noreply.github.com` | VegaAlbert | Albert Vega |
| `avegaa@edu.tecnocampus.cat` (nombre "VegaBuildTools") | VegaAlbert | Albert Vega |
| `148756462+viicc21@users.noreply.github.com` | viicc21 | Víctor |
| `vmartinezvi@edu.tecnocampus.cat` | viicc21 | Víctor |
| `165774805+jriberaif@users.noreply.github.com` | jriberaif | Joan |
| `jriberaif@edu.tecnocampus.cat` | jriberaif | Joan |
| `122433753+mjimenezco10@users.noreply.github.com` | mjimenezco10 | Marc |

Cambios:
- Conserva los dos comentarios del principio de la .mailmap y deja exactamente estas entradas (cada email va entre < y >):

    Albert Mora Costillo <79996549+albertm49@users.noreply.github.com>
    Albert Vega <146471424+VegaAlbert@users.noreply.github.com>
    Albert Vega <146471424+VegaAlbert@users.noreply.github.com> VegaBuildTools <avegaa@edu.tecnocampus.cat>
    mjimenezco10 <122433753+mjimenezco10@users.noreply.github.com>
    viicc21 <148756462+viicc21@users.noreply.github.com>
    viicc21 <148756462+viicc21@users.noreply.github.com> viicc21 <vmartinezvi@edu.tecnocampus.cat>
    Joan Ribera Fuster <165774805+jriberaif@users.noreply.github.com>
    Joan Ribera Fuster <165774805+jriberaif@users.noreply.github.com> jriberaif <jriberaif@edu.tecnocampus.cat>

- Antes de escribirla, lista las identidades reales sin la .mailmap: `git -c log.mailmap=false log --all --format='%an <%ae>' | sort | uniq -c`. Si aparece alguna que no está en la tabla de arriba, enséñamela y pregúntame de quién es; no adivines ni la asignes por el nombre.

Verificación (enséñame el resultado):
- `git shortlog -sne --all` muestra exactamente 5 líneas, una por miembro: Joan Ribera Fuster, viicc21, Albert Mora Costillo, mjimenezco10 y Albert Vega.
- Los totales coinciden con el recuento por persona sin .mailmap (a 11/12: Joan 52, Víctor 51, Albert Mora 47, Marc 39, Albert Vega 38; pueden haber subido con commits nuevos).
- `git blame backend/src/main/java/com/tecnocampus/LS2/protube_back/storage/MediaCleanupListener.java` muestra "Albert Vega" (lo creó en HH-93).

Empieza por "Antes de empezar".
```

(The block of entries was a fenced code block inside the prompt; it is indented here so that the prompt stays in one
block.)

## Notes

* Every raw identity of the history was in the table of the prompt (checked with `git -c log.mailmap=false log`), so
  no identity was assigned by its name.
* A `.mailmap` does not rewrite history: commits, authors and hashes stay the same, and GitHub ignores it. It only
  changes how `git shortlog`, `git log --use-mailmap` and `git blame` show the authors.
