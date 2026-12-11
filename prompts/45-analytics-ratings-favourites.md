# Ratings and favourites in the video analytics

**Approved on:** PENDING — proposed in the PR of branch `task/analytics-ratings-favourites`
**Approved by:** PENDING team review
**Used for:** adding the metrics of a feature (ratings, favourites) to the analytics of each video (US-11)

## Prompt

The prompt was written in Spanish and is kept verbatim below (NFR-07 asks to preserve the exact prompt). It is the
third task of a prompt with five tasks; its shared methodology part (develop up to date, one `task/` branch per task,
prompt file before coding, Conventional Commits citing the prompt, run what CI runs once at the end, the reviewer
agent of `.claude/agents`, PR into `develop` without merging it) is already the process of `AGENTS.md`. These tasks
have no Jira ticket, so the branch, the commits and the PR carry no key. Summary in English: "The analytics show
views, comments, comment likes and subscribers, but not the ratings and favourites. Add to each video its average
rating, the number of ratings and how many times it was saved as favourite. Correct empty state (no NaN nor a
misleading 0.0). Same access control as now (only the owner). Service, endpoint and E2E tests."

```text
### 3. Show ratings and favorites in the video analytics (US-11)
Las analíticas muestran visualizaciones, comentarios, likes de comentarios y suscriptores, pero no las métricas de las ampliaciones de valoraciones y favoritos.
- Añade a las analíticas de cada vídeo la valoración media (y el número de valoraciones) y el número de veces añadido a favoritos.
- Estado vacío correcto (sin valoraciones: "—" o el texto que ya se use, no NaN ni un 0.0 engañoso).
- Mismo control de acceso que las analíticas actuales (solo el propietario).
- Tests del servicio/endpoint y E2E: después de valorar y añadir a favoritos, las analíticas lo muestran.
```

## Notes

* Without ratings the API returns `averageRating: null` (as `GET /api/videos/{id}/rating` does) and the page shows "—",
  with the text "No ratings yet" for screen readers.
