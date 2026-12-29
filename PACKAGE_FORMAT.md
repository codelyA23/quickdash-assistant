# QDP v1 — ChatGPT to QuickDash Assistant contract

Deliver a standard ZIP named `restaurant-name.zip` with `manifest.json` at the archive root and optional files in `images/`. No enclosing directory. Standalone JSON is valid when it references no images. JSON must be UTF-8. Do not include passwords, OTPs, PINs, bank or mobile money account credentials.

## Example

```json
{
  "schema_version": 1,
  "job_id": "restaurant-stable-id",
  "business_name": "Restaurant name",
  "currency": "NLE",
  "vendor": {"store_name":"Restaurant name","zone":"Sierra Leone","module":"Food","address":null,"city":null,"state":null,"postal_code":null,"vat_tax":null,"tin":null,"preparation_time":null,"owner":{},"payment":{},"branding":{}},
  "defaults": {"availability":{"start":"09:00","end":"21:00"}},
  "policies": {"variations":"disabled","addons":"disabled","availability":"default","subcategory":"manual","nutrition":"disabled","translations":"disabled"},
  "items": [{"id":"chicken-pizza","name":"Chicken Pizza","description":"","category":"Pizza","price":null,"enabled":true,"variations":[],"addons":[],"tags":[],"images":{},"policies":{}}],
  "image_sources": [],
  "review_notes": ["Price needs confirmation."]
}
```

| Key | Rule |
|---|---|
| schema_version | Integer 1 |
| job_id | Stable unique ID, ASCII letters/digits/hyphens/underscores, 1–80 chars, begins alphanumeric |
| business_name | Actual business name |
| currency | NLE only; verify actual QuickDash currency before entering prices |
| vendor | Optional object with verified fields below |
| defaults | Optional object; e.g. availability `{start,end}` in 24-hour HH:mm, quantity integer |
| policies | Field-to-mode mapping (`auto`, `default`, `manual`, `disabled`) |
| items | Array up to 500. `id` unique within restaurant, `name` nonempty, `category` exact captured category or blank/null for review, `price` nonnegative number or null for review |
| image_sources | Optional source records, include relative path, original URL/source, license or vendor approval, actual/representative flag |
| review_notes | Optional array of unresolved issues for human review |

Item keys: `description`, `subcategory`, `quantity` (nonnegative integer), `discount` (`{"type":"Percent" or "Amount","value":number}`), `availability` (`{"start":"09:00","end":"21:00"}`), `variations`, `addons`, `nutrition`, `allergens`, `tags`, `translations`, `enabled`, `images`, `policies`.

Variations: array of groups like `{"name":"Size","type":"Single","required":true,"options":[{"name":"Small","additional_price":0},{"name":"Large","additional_price":40}]}`. Use `Multiple` only if customers may select multiple options. Additional prices are offsets from the item base price, never total option prices. Disabling preserves all data; app can split a single required group with approval. Add-ons can use descriptive records `{name,price}`; entry is manual until QuickDash's add-on catalog is tested. Arrays of verified strings can represent nutrition, allergens and tags. Translations may use language-keyed `{name,description}` objects. Never invent allergies or nutrition. If no verified information is available omit field or set null (do not mark allergen-free).

Images: `"images":{"thumbnail":"images/chicken-pizza.jpg","gallery":["images/chicken-pizza-02.jpg"]}`. Branding fields `vendor.branding.logo` and `vendor.branding.cover` follow the same path convention. JPG/JPEG/PNG/WebP; each at most 2,000,000 bytes, actual extension must match format. Root manifest max 1 MB; archive expanded max 100 MB, max 1000 entries. Image paths limited to `images/` with simple ASCII filenames. Logo 1:1, cover 3:1 per screenshots. Thumbnail 1:1 is a proposed convention, not verified. Use actual photos when licensed/authorized. Otherwise approved representative photos; record origin. Never use stock imagery deceptively.

Vendor keys: `store_name`, `zone`, `module`, `address`, `city`, `state`, `postal_code`, `vat_tax`, `tin`, `preparation_time`, `owner` (`first_name`, `last_name`, `phone`, `email`, `date_of_birth`), `payment` (`method`, `provider`, `payout_schedule`), `branding` (`logo`, `cover`). Minimize personal data. Current captured app marks Orange Money and Afri Money as coming soon; Q Money is the only captured available mobile money payout option. Use owner-entered credentials in QuickDash, not in ZIP.

Recognized category values (exact spelling): Rice & Noodles; Snacks; Chicken & Meat; Soups; Vegetarian; Drinks & Beverage; Burgers; Sides; Sandwiches; Smoothie; Ice Cream; Asian; Healthy; European; Sushi; African; Thai; Middle East; Soul Food/Black America; American; Indian; Dairy; Italian; Seafood; Breakfast; Main Course; Desserts; Starters; Salads; Bakery; Chinese; Fast Food; Mexican; Pizza.

Field policies: `name`, `description`, `category`, `subcategory`, `price`, `discount`, `quantity`, `variations`, `addons`, `nutrition`, `allergens`, `tags`, `availability`, `thumbnail`, `gallery`, `translations`. Unknown/optional data is never guessed to complete a form. In v1, missing item values inherit restaurant defaults; an explicit null prevents fallback. Missing required values must be completed by a person. If variation-dependent prices differ, retain all options and choose a valid base price; if the variation system is disabled, split only after review so sizes and prices are not silently lost.

Validate on a desktop before transferring: `python tools/validate_qdp.py restaurant-name.zip`.