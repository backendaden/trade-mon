import { useState } from 'react';
import { useParams, useNavigate, Link } from 'react-router-dom';

function Login() {
  const { role } = useParams();
  const navigate = useNavigate();

  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState('');

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError('');

    try {
      const response = await fetch('http://localhost:8080/api/users/login', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ username, password }),
      });

      if (response.ok) {
        const user = await response.json();
        navigate('/welcome', { state: { user } });
      } else {
        setError('Invalid username or password.');
      }
    } catch (err) {
      setError('Could not reach the server.');
    }
  };

  return (
    <div style={{ textAlign: 'center', marginTop: '100px' }}>
      <h1>{role === 'contractor' ? 'Contractor' : 'Customer'} Login</h1>

      <form onSubmit={handleSubmit} style={{ display: 'inline-block', textAlign: 'left' }}>
        <div style={{ marginBottom: '10px' }}>
          <label>Username:</label><br />
          <input value={username} onChange={(e) => setUsername(e.target.value)} />
        </div>

        <div style={{ marginBottom: '10px' }}>
          <label>Password:</label><br />
          <input
            type="password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
          />
        </div>

        {error && <p style={{ color: 'red' }}>{error}</p>}

        <button type="submit" style={{ marginTop: '10px' }}>Log In</button>
      </form>

      <p style={{ marginTop: '20px' }}>
        Don't have an account? <Link to={`/signup/${role}`}>Sign up</Link>
      </p>
    </div>
  );
}

export default Login;