import { useState } from 'react';
import './SkillInput.css';

/**
 * A contractor's list of the kinds of work they are good at ("Roofing",
 * "Gutters", "Deck repair"). Type one and press Enter or Add; each shows as a
 * removable chip. The limits match SkillMatcher.java on the server.
 */

export const MAX_SKILLS = 10;
const MAX_SKILL_LENGTH = 40;
const SKILL_PATTERN = /^[A-Za-z0-9 &'/-]+$/;

function checkSkill(skill, skills) {
  if (skill.length > MAX_SKILL_LENGTH) return `Keep each one to ${MAX_SKILL_LENGTH} characters or fewer.`;
  if (!SKILL_PATTERN.test(skill)) return 'Use letters, numbers, spaces, dashes, slashes, & or apostrophes.';
  if (skills.some((existing) => existing.toLowerCase() === skill.toLowerCase())) return `"${skill}" is already on your list.`;
  if (skills.length >= MAX_SKILLS) return `You can list up to ${MAX_SKILLS}. Remove one to add another.`;
  return '';
}

function SkillInput({ id, label, hint, skills, onChange }) {
  const [draft, setDraft] = useState('');
  const [error, setError] = useState('');

  // A comma separates entries, so "Roofing, Gutters" adds two at once.
  const addDraft = () => {
    const entries = draft.split(',').map((entry) => entry.trim().replace(/\s+/g, ' ')).filter(Boolean);
    if (entries.length === 0) return;

    const next = [...skills];
    for (const entry of entries) {
      const problem = checkSkill(entry, next);
      if (problem) {
        setError(problem);
        onChange(next);
        setDraft(entries.slice(entries.indexOf(entry)).join(', '));
        return;
      }
      next.push(entry);
    }
    onChange(next);
    setDraft('');
    setError('');
  };

  const handleKeyDown = (e) => {
    if (e.key === 'Enter') {
      e.preventDefault();
      addDraft();
    }
  };

  const handleRemove = (e) => {
    const skill = e.currentTarget.dataset.skill;
    onChange(skills.filter((item) => item !== skill));
    setError('');
  };

  const describedBy = [hint ? `${id}-hint` : '', error ? `${id}-error` : ''].filter(Boolean).join(' ');

  return (
    <div className="field skill-field">
      <label htmlFor={id} className="field-label">{label}</label>
      {hint && <p id={`${id}-hint`} className="field-hint">{hint}</p>}

      {skills.length > 0 && (
        <ul className="skill-chips" aria-label="Kinds of work you added">
          {skills.map((skill) => (
            <li key={skill} className="skill-chip">
              <span>{skill}</span>
              <button
                type="button"
                className="skill-chip-remove"
                data-skill={skill}
                aria-label={`Remove ${skill}`}
                onClick={handleRemove}
              >
                &times;
              </button>
            </li>
          ))}
        </ul>
      )}

      <div className="skill-entry">
        <input
          id={id}
          className="field-input"
          value={draft}
          aria-invalid={error ? 'true' : undefined}
          aria-describedby={describedBy || undefined}
          onChange={(e) => { setDraft(e.target.value); setError(''); }}
          onKeyDown={handleKeyDown}
        />
        <button
          type="button"
          className="btn btn-secondary"
          disabled={draft.trim() === '' || skills.length >= MAX_SKILLS}
          onClick={addDraft}
        >
          Add
        </button>
      </div>
      <p className="field-hint">{skills.length} of {MAX_SKILLS} added.</p>
      {error && <p className="field-error" id={`${id}-error`} role="alert">{error}</p>}
    </div>
  );
}

export default SkillInput;
