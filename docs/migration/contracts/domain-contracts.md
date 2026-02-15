# Domain Contracts (RN Target)

## Core entities
- `MealLog`
- `SavedMeal`
- `NutrientDetail`
- `NutritionTarget`
- `UserPreferences`
- `BackupBundle`

## Service interfaces

### AnalyzerService
- `analyzeImage(input: AnalyzeImageInput): Promise<AnalysisResult>`
- `analyzeText(input: AnalyzeTextInput): Promise<AnalysisResult>`
- `editAnalysis(input: EditAnalysisInput): Promise<AnalysisResult>`

### MealRepository
- `createMeal(meal)`
- `updateMeal(meal)`
- `deleteMeal(id)`
- `getMeal(id)`
- `listMealsByDate(date)`
- `listMeals()`

### SavedMealRepository
- `createSavedMeal(item)`
- `deleteSavedMeal(id)`
- `listSavedMeals()`

### NutritionTargetRepository
- `listTargets()`
- `replaceTargets(targets)`

### PreferencesRepository
- `getPreferences()`
- `updateSelectedModel(id)`
- `updateBackupSettings(settings)`
- `updateTheme(theme)`

### BackupService
- `exportBackup()`
- `importBackup(bundle, mode)`
- `validateBackup(bundle)`

### FitbitService
- `exchangeCode(code)`
- `refreshToken()`
- `logFood(meal)`
- `updateFoodLog(meal)`
- `deleteFoodLog(logId)`

## Policy notes
- All contracts should be platform-neutral and not expose Android/iOS classes.
- Errors should be typed/classified (auth/network/validation/parsing/storage).
