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

## MealLog
```ts
interface MealLog {
  id: string; // UUID on RN side
  foodName: string;
  nutrients: NutrientDetail[];
  timestamp: string; // ISO-8601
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
  meals: MealLog[];
  targets: NutritionTarget[];
}
```
