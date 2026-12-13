# DermaX
AI-powered skincare companion (Android, Kotlin, XML, Room).

## Who owns what
- Member 1: `ui/` and `res/`
- Member 2: `data/`
- Member 3: `ai/`

Only edit files in your own folder. Need a change elsewhere? Ask the owner.

## Git rules
- Never push directly to `main` after the skeleton is pushed.
- Branches: `ui`, `database`, `ai`. Merge via pull request.
- Pull from `main` before you start working.
- Never commit `local.properties` or API keys.

## Shared data fields (do not rename without telling everyone)
- User: id, name, ageGroup, skinType, concerns, budget, sensitivities
- SkinScan: id, userId, date, imagePath, acne, redness, pigmentation, pores
- Product: id, userId, name, brand, category, ingredients
- Ingredient: id, name, purpose, precautions, conflictsWith
- Routine: id, userId, type (MORNING/NIGHT), stepOrder, productName, reason
- ChatHistory: id, userId, message, response, timestamp
