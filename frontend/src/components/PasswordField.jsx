import { useState } from 'react';

/**
 * Password input with a Show/Hide button inside it. Text rather than an eye
 * icon, so the button says exactly what it will do.
 */
function PasswordField({ id, name, label, value, onChange, autoComplete, invalid, hint }) {
  const [visible, setVisible] = useState(false);

  const handleToggle = () => {
    setVisible((current) => !current);
  };

  const hintId = hint ? `${id}-hint` : undefined;

  return (
    <div className="field">
      <label htmlFor={id} className="field-label">{label}</label>
      <div className="password-wrap">
        <input
          id={id}
          name={name}
          className="field-input password-input"
          type={visible ? 'text' : 'password'}
          autoComplete={autoComplete}
          aria-invalid={invalid}
          aria-describedby={hintId}
          value={value}
          onChange={onChange}
        />
        <button
          type="button"
          className="password-toggle"
          aria-controls={id}
          aria-pressed={visible}
          onClick={handleToggle}
        >
          {visible ? 'Hide' : 'Show'}
        </button>
      </div>
      {hint && <p id={hintId} className="field-hint">{hint}</p>}
    </div>
  );
}

export default PasswordField;
