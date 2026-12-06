# Kanbu blog

The app's Blog page (side menu → Blog) shows the posts in `posts.json`. To publish a post, add an entry at the top of `posts` and push it to `main`; the app picks it up within a few minutes.

```json
{
  "id": "2026-12-24-holiday",
  "date": "2026-12-24",
  "tag": "News",
  "title": "Short title",
  "body": "The post text. Blank lines start new paragraphs.",
  "link": "https://example.com/optional-read-more"
}
```

- `id` must be unique; a new id is what makes the side menu show a dot for an unread post.
- `date` is `YYYY-MM-DD`; posts show newest first.
- `tag` (optional) is a short label such as `Update` or `News`.
- `link` (optional) adds a "Read more" button.
