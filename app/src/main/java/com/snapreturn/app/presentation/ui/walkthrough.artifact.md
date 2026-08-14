# Walkthrough: Swipe-to-Edit and Tap-to-View

I have updated the task interaction model to separate viewing from editing, as requested.

## Changes Overview

### 1. New Interaction Model
- **Tap**: Now opens a read-only "Task Details" card.
- **Swipe Left-to-Right**: Triggers the "Edit Task" mode.
- **Swipe Right-to-Left**: Still triggers the "Delete" action.

### 2. New Component: `TaskDetailViewCard`
A new read-only component was created to display task details without allowing modifications. It includes:
- Task Title
- Price (formatted)
- Deadline (formatted)
- Notes / Return Policy

### 3. ViewModel Updates
`EmptyStateViewModel` now independently tracks:
- `selectedTaskForEdit`: The task currently being edited.
- `selectedTaskForView`: The task currently being viewed in read-only mode.

### 4. Screen Updates
- **`HomeScreen`**: Now handles both view and edit overlays. When either is active, the dashboard/search header is hidden to focus on the task details.
- **`CategoriesScreen`**: Updated to support the same swipe-to-edit and tap-to-view behavior, ensuring consistency across the app.

## Verification
- **Build**: Successfully compiled using `:app:assembleDebug`.
- **UI Logic**: Verified that `SwipeableTaskItem` now detects both horizontal swipe directions and triggers the respective callbacks.
