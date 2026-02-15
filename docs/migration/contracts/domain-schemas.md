# Canonical Domain Schemas (RN)

> Source of truth for cross-feature TypeScript model shapes.

## NutrientDetail
```ts
interface NutrientDetail {
  name: string;
  amount: number;
  unit: string;
  percentOfDailyNeeds?: number;
}
```

## MealLog (normalized app model)
```ts
interface MealLog {
  id: string; // internal RN identifier (UUID/string key)
  foodName: string;
  nutrients: NutrientDetail[];
  timestamp: string; // ISO-8601 in normalized domain model
  imageFileName?: string | null;
  fitbitLogId?: number | null;
}
```

## MealLogV1 (legacy backup compatibility)
```ts
interface MealLogV1 {
  id: number; // Android LoggedMeal.id (Long)
  foodName: string;
  nutrients: NutrientDetail[];
  timestamp: number; // Android LoggedMeal.timestamp epoch millis (Long)
  imageFileName?: string | null;
  fitbitLogId?: number | null;
}
```

## SavedMeal
```ts
interface SavedMeal {
  id: string;
  name: string;
  imageFileName?: string | null;
  nutrients: NutrientDetail[];
}
```

## NutritionTarget
```ts
interface NutritionTarget {
  name: string;
  targetAmount: number;
}
```

## UserPreferences
```ts
interface UserPreferences {
  selectedModelId: string;
  isAutoBackupEnabled: boolean;
  shouldOverrideBackup: boolean;
  backupFolderUri?: string | null;
  theme: 'LIGHT' | 'DARK' | 'SYSTEM';
  profile: {
    weight: string;
    height: string;
    age: string;
    gender: string;
    activityLevel: string;
    goal: string;
  };
}
```

## BackupBundle (v1 compatibility)
```ts
interface BackupBundleV1 {
  backupVersion: 1;
  exportDate: string; // ISO-8601
  userModelSelection: string;
  meals: MealLogV1[]; // preserve Android numeric id/timestamp types
  targets: NutritionTarget[];
}
```

## Required transform for normalized runtime usage
```ts
function normalizeMealFromV1(meal: MealLogV1): MealLog {
  return {
    ...meal,
    id: String(meal.id),
    timestamp: new Date(meal.timestamp).toISOString(),
  };
}
```
