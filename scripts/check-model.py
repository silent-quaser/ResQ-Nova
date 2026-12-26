"""Replay held-out sessions through the shipped inference service, without training."""
from pathlib import Path
import sys
import json
import pandas as pd
ROOT = Path(__file__).resolve().parents[1]
sys.path[:0] = [str(ROOT/'backend'),str(ROOT/'machine-learning/training')]
from train_models import _group_split, CLASSES, DATASET_PATH
from app.services.ml_service import ml_service
df = pd.read_csv(DATASET_PATH)
tr,va,te = _group_split(df)
parts = [set(df.iloc[idx].session_id) for idx in (tr,va,te)]
assert sum(map(len,parts)) == len(set.union(*parts))
print('Unique train, validation, test sessions:',list(map(len,parts)))
cm = [[0]*len(CLASSES) for _ in CLASSES]
for row in df.iloc[te].to_dict('records'):
    pred = ml_service.predict(row)
    cm[CLASSES.index(row['label'])][CLASSES.index(pred['predicted_class'])] += 1
print('Confusion matrix',cm)
metrics=json.loads((ROOT/'machine-learning/evaluation/metrics.json').read_text())
expected=next(m for m in metrics['models'] if m['model_name']==metrics['selected_model'])
assert cm==expected['confusion_matrix'], 'Backend results differ from saved metrics'
print('Correct:',sum(cm[i][i] for i in range(len(cm))), 'of', len(te))
print('False positives:',sum(cm[0][1:]), 'of',sum(cm[0]))
